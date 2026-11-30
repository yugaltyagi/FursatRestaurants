package com.example.fursatrestaurants.data.repo

import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.local.toMap
import com.example.fursatrestaurants.data.local.toOrderOrNull
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.OrderLine
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.util.KitchenDelivery
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.Validators
import com.example.fursatrestaurants.util.newOrderId
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest
class OrderRepository(
    private val store: LocalStore,
    private val auth: AuthRepository,
    private val cart: CartRepository,
    private val menu: MenuRepository,
    private val branches: BranchRepository,
    private val scope: CoroutineScope,
) {
    private val firestore: FirebaseFirestore? = if (FirebaseGate.ready) FirebaseFirestore.getInstance() else null
    private val overrides = linkedMapOf<String, Order>()
    private var registration: ListenerRegistration? = null
    private var listenKey: String? = null
    private var pendingOrderSignature: String? = null
    private var pendingOrderId: String? = null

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
                    val key = ready?.let { "${it.user.id}:${it.user.role.name}:${it.user.branchId.orEmpty()}" }
                    if (key == listenKey) return@collect
                    listenKey = key
                    registration?.remove()
                    registration = null
                    if (ready == null) {
                        _orders.value = emptyList()
                        _loading.value = false
                        return@collect
                    }
                    watch(ready.user.id, ready.user.role, ready.user.branchId)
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
        payOnline: Boolean = false,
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
        if (deliveryLatitude == null || deliveryLongitude == null) {
            return Result.failure(IllegalArgumentException("Choose a precise map pin for your delivery address"))
        }
        val branch = branches.nearest(deliveryLatitude, deliveryLongitude)
            ?: return Result.failure(IllegalArgumentException("Delivery isn’t available at this address yet. Please contact Fursat."))
        val distanceKm = branches.deliveryDistance(branch, deliveryLatitude, deliveryLongitude)
            ?: return Result.failure(IllegalArgumentException("Delivery isn’t available at this address yet."))
        if (distanceKm > branch.deliveryRadiusKm) {
            return Result.failure(IllegalArgumentException("Delivery isn’t available at this address. The nearest Fursat branch is outside its delivery area."))
        }
        items.firstOrNull { menu.food(it.foodId)?.branchIds?.contains(branch.id) != true }?.let { item ->
            return Result.failure(IllegalArgumentException("${item.name} isn’t on the ${branch.name} menu. Please update your cart."))
        }
        items.firstOrNull { item ->
            branches.stock(branch.id, item.foodId)?.let { it.availablePortions < item.quantity } == true ||
                !branches.isAvailable(branch.id, item.foodId)
        }?.let { item ->
            return Result.failure(IllegalArgumentException("${item.name} is currently out of stock at ${branch.name}."))
        }
        val subtotal = Pricing.subtotal(items)
        val pricing = Pricing.breakdown(subtotal)
        val now = System.currentTimeMillis()
        val prepMinutes = KitchenDelivery.AVERAGE_PREPARATION_MINUTES
        val travelMinutes = KitchenDelivery.estimatedTravelMinutes(distanceKm)
        val signature = submissionSignature(
            user.id, name, phone, address, deliveryLatitude, deliveryLongitude,
            deliveryMapsLink, branch.id, payOnline, items,
        )
        val orderId = if (signature == pendingOrderSignature) {
            pendingOrderId ?: newOrderId(orders.value.map { it.id }.toSet())
        } else {
            newOrderId(orders.value.map { it.id }.toSet())
        }
        pendingOrderSignature = signature
        pendingOrderId = orderId
        val order = Order(
            id = orderId,
            userId = user.id,
            customerName = name.trim(),
            phone = Validators.normalizePhone(phone),
            address = address.trim(),
            items = items.map {
                OrderLine(
                    it.foodId,
                    it.name,
                    it.quantity,
                    it.unitPrice,
                    it.addonSummary,
                    it.lineTotal,
                    menu.food(it.foodId)?.cookTimeMinutes ?: 20,
                    it.addonIds,
                    it.priceOptionLabel,
                )
            },
            subtotal = subtotal,
            tax = pricing.tax,
            deliveryFee = pricing.deliveryFee,
            total = pricing.total,
            status = if (payOnline) OrderStatus.PAYMENT_PENDING else OrderStatus.RECEIVED,
            createdAt = now,
            updatedAt = now,
            deliveryLatitude = deliveryLatitude,
            deliveryLongitude = deliveryLongitude,
            deliveryMapsLink = deliveryMapsLink?.takeIf(String::isNotBlank),
            estimatedPrepMinutes = prepMinutes,
            distanceKm = distanceKm,
            estimatedDeliveryMinutes = travelMinutes,
            estimatedArrivalAt = now + (prepMinutes + travelMinutes) * 60_000L,
            branchId = branch.id,
            paymentMethod = if (payOnline) "Cashfree" else Order.PAY_ON_DELIVERY,
            discountAmount = pricing.discountAmount,
            appliedOffer = pricing.appliedOffer,
        )
        if (FirebaseGate.ready) {
            try {
                // A locally restored profile is not proof that Firebase still has a
                // usable credential. Refresh it before the callable so devices with
                // stale cached ID tokens fail here with a clear sign-in message.
                val firebaseUser = FirebaseAuth.getInstance().currentUser
                    ?: return Result.failure(IllegalStateException("Your sign-in has expired. Sign in again, then retry."))
                if (firebaseUser.uid != user.id) {
                    return Result.failure(IllegalStateException("Your account session is out of date. Sign out and sign in again."))
                }
                try {
                    firebaseUser.getIdToken(true).remote()
                } catch (error: Exception) {
                    return Result.failure(IllegalStateException(
                        "Could not refresh the Firebase sign-in token: ${error.message ?: error.javaClass.simpleName}",
                        error,
                    ))
                }
                FirebaseFunctions.getInstance("asia-south2")
                    .getHttpsCallable("createOrder")
                    .call(mapOf("orderId" to order.id, "order" to order.toMap()))
                    .remote()
            } catch (error: Exception) {
                val message = "Order request failed: ${error.message ?: error.javaClass.simpleName}"
                return Result.failure(IllegalStateException(message, error))
            }
        }
        pendingOrderSignature = null
        pendingOrderId = null
        upsert(order)
        if (!payOnline) cart.clear()
        auth.updateProfile(order.customerName, order.phone, order.address)
        return Result.success(order)
    }

    private fun submissionSignature(
        userId: String,
        name: String,
        phone: String,
        address: String,
        latitude: Double?,
        longitude: Double?,
        mapsLink: String?,
        branchId: String,
        payOnline: Boolean,
        items: List<com.example.fursatrestaurants.data.model.CartItem>,
    ): String {
        val payload = buildString {
            listOf(userId, name.trim(), phone, address.trim(), latitude, longitude, mapsLink, branchId, payOnline)
                .forEach { value ->
                    val text = value?.toString().orEmpty()
                    append(text.length).append(':').append(text)
                }
            items.sortedBy { it.key }.forEach { item ->
                listOf(item.key, item.quantity, item.unitPrice, item.lineTotal)
                    .forEach { value ->
                        val text = value.toString()
                        append(text.length).append(':').append(text)
                    }
            }
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray())
            .joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
    }

    suspend fun updateStatus(orderId: String, status: OrderStatus, rejectionReason: String? = null): Result<Unit> {
        val role = auth.current()?.role
        if (role != UserRole.STAFF && role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        if (status == OrderStatus.REJECTED && rejectionReason.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Choose a reason for rejecting this order"))
        }
        val existing = order(orderId) ?: return Result.failure(IllegalArgumentException("Order not found"))
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            status = status,
            updatedAt = now,
            rejectionReason = if (status == OrderStatus.REJECTED) rejectionReason?.trim() else existing.rejectionReason,
            estimatedArrivalAt = if (status == OrderStatus.READY && existing.estimatedDeliveryMinutes != null) {
                now + existing.estimatedDeliveryMinutes * 60_000L
            } else existing.estimatedArrivalAt,
        )
        if (FirebaseGate.ready) {
            try {
                val fields = mutableMapOf<String, Any>("status" to status.name, "updatedAt" to updated.updatedAt)
                updated.estimatedArrivalAt?.let { fields["estimatedArrivalAt"] = it }
                updated.rejectionReason?.let { fields["rejectionReason"] = it }
                firestore?.collection("orders")?.document(orderId)?.update(fields)?.remote()
            } catch (error: Exception) {
                val message = if (error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    "Firestore blocked this status update. Publish the latest Firestore rules, then try again."
                } else {
                    "Could not update the status. Check your connection and try again."
                }
                return Result.failure(IllegalStateException(message, error))
            }
        }
        upsert(updated)
        return Result.success(Unit)
    }

    suspend fun respondToIncomingOrder(orderId: String, accepted: Boolean, rejectionReason: String? = null): Result<Unit> {
        if (!accepted && rejectionReason.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Choose a reason for rejecting this order"))
        }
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
            if (accepted) {
                val required = existing.items.groupBy { it.foodId }.mapValues { (_, lines) -> lines.sumOf { it.quantity } }
                val tracked = required.mapNotNull { (foodId, quantity) ->
                    branches.stock(existing.branchId, foodId)?.let { it to quantity }
                }
                tracked.firstOrNull { (stock, quantity) -> stock.availablePortions < quantity }?.let {
                    return Result.failure(IllegalStateException("Not enough stock to accept this order. Update inventory or reject the order."))
                }
                for ((stock, quantity) in tracked) {
                    val update = branches.saveStock(stock.branchId, stock.foodId, stock.availablePortions - quantity, stock.lowStockThreshold)
                    if (update.isFailure) return update
                }
            }
            return updateStatus(orderId, targetStatus, rejectionReason)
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
                val branchId = snapshot.getString("branchId") ?: "ashok_nagar"
                val lines = (snapshot.get("items") as? List<*>)
                    ?.mapNotNull { it as? Map<*, *> }
                    ?.mapNotNull { line ->
                        val foodId = line["foodId"] as? String ?: return@mapNotNull null
                        val quantity = (line["quantity"] as? Number)?.toInt() ?: 0
                        foodId to quantity
                    }.orEmpty()
                    .groupBy({ it.first }, { it.second })
                    .map { (foodId, quantities) -> foodId to quantities.sum() }
                // Rejecting an order must not depend on whether inventory has
                // already been set up. Only read stock documents for acceptance.
                val stockRefs = if (accepted) lines.map { (foodId, _) ->
                    db.collection("inventory").document("${branchId}_${foodId}")
                } else emptyList()
                val stockSnapshots = stockRefs.map(transaction::get)
                if (accepted) {
                    stockSnapshots.forEachIndexed { index, stock ->
                        if (!stock.exists()) return@forEachIndexed
                        val requested = lines[index].second
                        val available = stock.getLong("availablePortions")?.toInt() ?: 0
                        if (available < requested) throw IllegalStateException("Not enough stock to accept this order. Update inventory or reject the order.")
                    }
                    stockSnapshots.forEachIndexed { index, stock ->
                        if (stock.exists()) {
                            val requested = lines[index].second
                            transaction.update(stockRefs[index], mapOf(
                                "availablePortions" to ((stock.getLong("availablePortions") ?: 0L).toInt() - requested),
                                "updatedAt" to updatedAt,
                            ))
                            transaction.set(
                                db.collection("branchMenuAvailability").document("${branchId}_${lines[index].first}"),
                                mapOf(
                                    "branchId" to branchId,
                                    "foodId" to lines[index].first,
                                    "available" to ((stock.getLong("availablePortions") ?: 0L).toInt() - requested > 0),
                                ),
                            )
                        }
                    }
                }
                val fields = mutableMapOf<String, Any>("status" to targetStatus.name, "updatedAt" to updatedAt)
                if (!accepted) fields["rejectionReason"] = rejectionReason!!.trim()
                transaction.update(reference, fields)
                true
            }.remote()
            order(orderId)?.let { existing ->
                upsert(existing.copy(status = targetStatus, updatedAt = updatedAt, rejectionReason = rejectionReason?.trim()))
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

    private fun watch(userId: String, role: UserRole, branchId: String?) {
        val db = firestore ?: return
        _loading.value = true
        val query = if (role == UserRole.CUSTOMER) {
            db.collection("orders").whereEqualTo("userId", userId)
        } else if (role == UserRole.STAFF) {
            if (branchId.isNullOrBlank()) {
                _orders.value = emptyList()
                _loading.value = false
                _error.value = "Ask an admin to assign your staff account to a branch."
                return
            }
            db.collection("orders").whereEqualTo("branchId", branchId)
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
