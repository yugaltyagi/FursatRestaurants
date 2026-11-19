package com.example.fursatrestaurants.data.repo

import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.local.toMap
import com.example.fursatrestaurants.data.local.toOrderOrNull
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.OrderLine
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.Validators
import com.example.fursatrestaurants.util.newOrderId
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
class OrderRepository(
    private val store: LocalStore,
    private val auth: AuthRepository,
    private val cart: CartRepository,
    private val scope: CoroutineScope,
) {
    private val firestore: FirebaseFirestore? = if (FirebaseGate.ready) FirebaseFirestore.getInstance() else null
    private val overrides = linkedMapOf<String, Order>()
    private var registration: ListenerRegistration? = null
    private var listenKey: String? = null

    private val _orders = MutableStateFlow(if (FirebaseGate.ready) emptyList() else store.orders())
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _loading = MutableStateFlow(FirebaseGate.ready)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        if (FirebaseGate.ready) {
            scope.launch {
                auth.session.collect { state ->
                    val ready = state as? Session.Ready
                    val key = ready?.let { "${it.user.id}:${it.user.role.name}" }
                    if (key == listenKey) return@collect
                    listenKey = key
                    registration?.remove()
                    registration = null
                    if (ready == null) {
                        _orders.value = emptyList()
                        _loading.value = false
                        return@collect
                    }
                    watch(ready.user.id, ready.user.role)
                }
            }
        }
    }

    fun order(id: String): Order? = orders.value.find { it.id == id }

    suspend fun place(
        name: String,
        phone: String,
        address: String,
        deliveryLatitude: Double? = null,
        deliveryLongitude: Double? = null,
        deliveryMapsLink: String? = null,
    ): Result<Order> {
        val user = auth.current() ?: return Result.failure(IllegalArgumentException("Sign in required"))
        val items = cart.currentItems()
        if (items.isEmpty()) return Result.failure(IllegalArgumentException("Your cart is empty"))
        items.firstOrNull { !it.available }?.let { item ->
            return Result.failure(IllegalArgumentException("${item.name} is no longer available. Remove it to continue."))
        }
        if (!Validators.isName(name) || !Validators.isPhone(phone) || !Validators.isAddress(address)) {
            return Result.failure(IllegalArgumentException("Check the name, phone, and address"))
        }
        val subtotal = Pricing.subtotal(items)
        val now = System.currentTimeMillis()
        val order = Order(
            id = newOrderId(orders.value.map { it.id }.toSet()),
            userId = user.id,
            customerName = name.trim(),
            phone = Validators.normalizePhone(phone),
            address = address.trim(),
            items = items.map {
                OrderLine(it.foodId, it.name, it.quantity, it.unitPrice, it.addonSummary, it.lineTotal)
            },
            subtotal = subtotal,
            tax = Pricing.tax(subtotal),
            deliveryFee = Pricing.delivery(subtotal),
            total = Pricing.total(subtotal),
            status = OrderStatus.RECEIVED,
            createdAt = now,
            updatedAt = now,
            deliveryLatitude = deliveryLatitude,
            deliveryLongitude = deliveryLongitude,
            deliveryMapsLink = deliveryMapsLink?.takeIf(String::isNotBlank),
        )
        if (FirebaseGate.ready) {
            try {
                firestore?.collection("orders")?.document(order.id)?.set(order.toMap())?.remote()
            } catch (error: Exception) {
                return Result.failure(IllegalStateException("Could not place the order. Check your connection."))
            }
        }
        upsert(order)
        cart.clear()
        auth.updateProfile(order.customerName, order.phone, order.address)
        return Result.success(order)
    }

    suspend fun updateStatus(orderId: String, status: OrderStatus): Result<Unit> {
        val role = auth.current()?.role
        if (role != UserRole.STAFF && role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        val existing = order(orderId) ?: return Result.failure(IllegalArgumentException("Order not found"))
        val updated = existing.copy(status = status, updatedAt = System.currentTimeMillis())
        if (FirebaseGate.ready) {
            try {
                firestore?.collection("orders")?.document(orderId)?.update(
                    mapOf("status" to status.name, "updatedAt" to updated.updatedAt),
                )?.remote()
            } catch (error: Exception) {
                return Result.failure(IllegalStateException("Could not update the status"))
            }
        }
        upsert(updated)
        return Result.success(Unit)
    }

    suspend fun respondToIncomingOrder(orderId: String, accepted: Boolean): Result<Unit> {
        val targetStatus = if (accepted) OrderStatus.PREPARING else OrderStatus.REJECTED
        if (!FirebaseGate.ready) {
            val role = auth.current()?.role
            if (role != UserRole.STAFF && role != UserRole.ADMIN) {
                return Result.failure(IllegalArgumentException("Not allowed"))
            }
            val existing = order(orderId) ?: return Result.failure(IllegalArgumentException("Order not found"))
            if (existing.status != OrderStatus.RECEIVED) {
                return Result.failure(IllegalStateException("This order has already been handled"))
            }
            return updateStatus(orderId, targetStatus)
        }

        return try {
            val db = firestore ?: return Result.failure(IllegalStateException("Firebase is unavailable"))
            val reference = db.collection("orders").document(orderId)
            val updatedAt = System.currentTimeMillis()
            db.runTransaction { transaction ->
                val snapshot = transaction.get(reference)
                if (!snapshot.exists() || snapshot.getString("status") != OrderStatus.RECEIVED.name) {
                    throw IllegalStateException("This order has already been handled")
                }
                transaction.update(reference, "status", targetStatus.name, "updatedAt", updatedAt)
                true
            }.remote()
            order(orderId)?.let { existing ->
                upsert(existing.copy(status = targetStatus, updatedAt = updatedAt))
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException(error.message ?: "Could not respond to this order"))
        }
    }

    suspend fun submitFeedback(orderId: String, stars: Int, note: String): Result<Unit> {
        val user = auth.current() ?: return Result.failure(IllegalArgumentException("Sign in required"))
        if (stars !in 1..5) return Result.failure(IllegalArgumentException("Choose a star rating"))
        val existing = order(orderId) ?: return Result.failure(IllegalArgumentException("Order not found"))
        if (existing.userId != user.id) return Result.failure(IllegalArgumentException("Not allowed"))
        if (existing.status != OrderStatus.DELIVERED) {
            return Result.failure(IllegalArgumentException("You can rate an order after it is delivered"))
        }
        val feedback = note.trim().ifBlank { null }
        val updated = existing.copy(
            rating = stars,
            feedback = feedback,
            updatedAt = System.currentTimeMillis(),
        )
        if (FirebaseGate.ready) {
            try {
                val payload = mutableMapOf<String, Any>(
                    "rating" to stars,
                    "updatedAt" to updated.updatedAt,
                    "feedback" to feedback.orEmpty(),
                )
                firestore?.collection("orders")?.document(orderId)?.update(payload)?.remote()
            } catch (error: Exception) {
                return Result.failure(IllegalStateException("Could not send your feedback"))
            }
        }
        upsert(updated)
        return Result.success(Unit)
    }

    private fun watch(userId: String, role: UserRole) {
        val db = firestore ?: return
        _loading.value = true
        val query = if (role == UserRole.CUSTOMER) {
            db.collection("orders").whereEqualTo("userId", userId)
        } else {
            db.collection("orders")
        }
        registration = query.addSnapshotListener { snap, error ->
            if (error != null) {
                _loading.value = false
                _error.value = "Orders could not be refreshed."
                return@addSnapshotListener
            }
            _error.value = null
            val remote = snap?.documents?.mapNotNull { it.toOrderOrNull() }.orEmpty()
            applyServer(remote)
        }
    }

    private fun applyServer(remote: List<Order>) {
        val merged = remote.associateBy { it.id }.toMutableMap()
        val iterator = overrides.iterator()
        while (iterator.hasNext()) {
            val override = iterator.next().value
            val server = merged[override.id]
            if (server == null || server.updatedAt < override.updatedAt) {
                merged[override.id] = override
            } else {
                iterator.remove()
            }
        }
        _orders.value = merged.values.sortedByDescending { it.createdAt }
        _loading.value = false
        store.saveOrders(_orders.value)
    }

    private fun upsert(order: Order) {
        if (FirebaseGate.ready) overrides[order.id] = order
        val merged = _orders.value.associateBy { it.id }.toMutableMap()
        merged[order.id] = order
        _orders.value = merged.values.sortedByDescending { it.createdAt }
        if (!FirebaseGate.ready) store.saveOrders(_orders.value)
    }
}
