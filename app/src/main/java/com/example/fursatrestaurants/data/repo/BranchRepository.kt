package com.example.fursatrestaurants.data.repo

import com.example.fursatrestaurants.data.local.toBranchOrNull
import com.example.fursatrestaurants.data.local.toBranchAvailabilityOrNull
import com.example.fursatrestaurants.data.local.toInventoryOrNull
import com.example.fursatrestaurants.data.local.toMap
import com.example.fursatrestaurants.data.model.Branch
import com.example.fursatrestaurants.data.model.BranchMenuAvailability
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.InventoryStock
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserProfile
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.util.KitchenDelivery
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.random.Random

class BranchRepository(
    private val auth: AuthRepository,
    private val scope: CoroutineScope,
) {
    private val firestore = if (FirebaseGate.ready) FirebaseFirestore.getInstance() else null
    private var branchesListener: ListenerRegistration? = null
    private var inventoryListener: ListenerRegistration? = null
    private var inventoryListenKey: String? = null
    private var seededDefaults = false
    private val _branches = MutableStateFlow(defaultBranches())
    val branches: StateFlow<List<Branch>> = _branches.asStateFlow()
    private val _inventory = MutableStateFlow<List<InventoryStock>>(emptyList())
    val inventory: StateFlow<List<InventoryStock>> = _inventory.asStateFlow()
    private val _availability = MutableStateFlow<List<BranchMenuAvailability>>(emptyList())
    val availability: StateFlow<List<BranchMenuAvailability>> = _availability.asStateFlow()
    @Volatile private var lastCustomerLocation: CachedCustomerLocation? = null

    init {
        scope.launch {
            auth.session.collect { state ->
                val ready = state as? Session.Ready
                if (ready != null) startCloud(ready.user) else stopCloud()
            }
        }
    }

    fun nearest(latitude: Double, longitude: Double): Branch? = _branches.value
        .filter { it.isActive && it.isConfigured }
        .minByOrNull { branch -> KitchenDelivery.distanceKm(latitude, longitude, branch.latitude!!, branch.longitude!!) }

    fun nearestConfigured(latitude: Double, longitude: Double): Branch? = _branches.value
        .filter { it.isConfigured }
        .minByOrNull { branch -> KitchenDelivery.distanceKm(latitude, longitude, branch.latitude!!, branch.longitude!!) }

    fun cachedCustomerLocation(): CachedCustomerLocation? = lastCustomerLocation

    fun rememberCustomerLocation(latitude: Double, longitude: Double, isDeviceLocation: Boolean = true) {
        lastCustomerLocation = CachedCustomerLocation(latitude, longitude, System.currentTimeMillis(), isDeviceLocation)
    }

    fun deliveryDistance(branch: Branch, latitude: Double, longitude: Double): Double? =
        if (branch.isConfigured) KitchenDelivery.distanceKm(latitude, longitude, branch.latitude!!, branch.longitude!!) else null

    fun stock(branchId: String, foodId: String): InventoryStock? = _inventory.value.firstOrNull {
        it.branchId == branchId && it.foodId == foodId
    }

    fun isAvailable(branchId: String, foodId: String): Boolean = _availability.value
        .firstOrNull { it.branchId == branchId && it.foodId == foodId }?.isAvailable != false

    suspend fun saveBranch(branch: Branch): Result<Unit> {
        if (auth.current()?.role != UserRole.ADMIN) return Result.failure(IllegalArgumentException("Admin access required"))
        if (branch.name.isBlank() || branch.address.isBlank()) return Result.failure(IllegalArgumentException("Enter a branch name and address"))
        if (branch.deliveryRadiusKm <= 0.0 || branch.deliveryRadiusKm > 50.0) return Result.failure(IllegalArgumentException("Delivery radius must be between 0 and 50 km"))
        if ((branch.latitude == null) != (branch.longitude == null)) return Result.failure(IllegalArgumentException("Enter both map coordinates, or leave both empty"))
        val next = _branches.value.filterNot { it.id == branch.id } + branch
        return try {
            firestore?.collection("branches")?.document(branch.id)?.set(branch.toMap())?.remote()
            _branches.value = next.sortedBy { it.name }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Could not update this branch in the cloud."))
        }
    }

    suspend fun saveStock(branchId: String, foodId: String, portions: Int, lowStockThreshold: Int): Result<Unit> {
        val user = auth.current() ?: return Result.failure(IllegalArgumentException("Sign in required"))
        if (user.role != UserRole.ADMIN && (user.role != UserRole.STAFF || user.branchId != branchId)) {
            return Result.failure(IllegalArgumentException("You can only manage your assigned branch stock"))
        }
        if (portions < 0 || lowStockThreshold < 0) return Result.failure(IllegalArgumentException("Stock values cannot be negative"))
        val id = "${branchId}_${foodId}"
        val stock = InventoryStock(id, branchId, foodId, portions, lowStockThreshold, System.currentTimeMillis())
        _inventory.value = _inventory.value.filterNot { it.id == id } + stock
        val availability = BranchMenuAvailability(branchId, foodId, portions > 0)
        _availability.value = _availability.value.filterNot { it.branchId == branchId && it.foodId == foodId } + availability
        return try {
            val db = firestore
            if (db != null) {
                val batch = db.batch()
                batch.set(db.collection("inventory").document(id), stock.toMap())
                batch.set(db.collection("branchMenuAvailability").document(id), mapOf(
                    "branchId" to branchId,
                    "foodId" to foodId,
                    "available" to (portions > 0),
                ))
                batch.commit().remote()
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Stock changed on this device, but the cloud update failed."))
        }
    }

    suspend fun setRandomStartingStock(branchFoods: List<Pair<Branch, FoodItem>>): Result<Int> {
        if (auth.current()?.role != UserRole.ADMIN) return Result.failure(IllegalArgumentException("Admin access required"))
        val pairs = branchFoods
            .filter { (branch, food) -> branch.isActive && branch.id in food.branchIds }
            .distinctBy { (branch, food) -> "${branch.id}_${food.id}" }
        if (pairs.isEmpty()) return Result.failure(IllegalStateException("No active branch dishes are assigned yet"))
        val db = firestore
        return try {
            val now = System.currentTimeMillis()
            val stocks = pairs.map { (branch, food) ->
                InventoryStock(
                    id = "${branch.id}_${food.id}",
                    branchId = branch.id,
                    foodId = food.id,
                    availablePortions = Random.nextInt(6, 21),
                    lowStockThreshold = 5,
                    updatedAt = now,
                )
            }
            if (db != null) {
                // Firestore batches allow at most 500 writes; each dish writes
                // both its stock count and its customer-facing availability.
                stocks.chunked(200).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { stock ->
                        batch.set(db.collection("inventory").document(stock.id), stock.toMap())
                        batch.set(
                            db.collection("branchMenuAvailability").document(stock.id),
                            mapOf("branchId" to stock.branchId, "foodId" to stock.foodId, "available" to true),
                        )
                    }
                    batch.commit().remote()
                }
            }
            _inventory.value = (_inventory.value.filterNot { old -> stocks.any { it.id == old.id } } + stocks)
            _availability.value = (_availability.value.filterNot { old -> stocks.any { it.branchId == old.branchId && it.foodId == old.foodId } } +
                stocks.map { BranchMenuAvailability(it.branchId, it.foodId, true) })
            Result.success(stocks.size)
        } catch (error: Exception) {
            Result.failure(IllegalStateException(error.message ?: "Could not set starting stock"))
        }
    }

    suspend fun deleteStock(stock: InventoryStock): Result<Unit> {
        val user = auth.current() ?: return Result.failure(IllegalArgumentException("Sign in required"))
        if (user.role != UserRole.ADMIN && (user.role != UserRole.STAFF || user.branchId != stock.branchId)) {
            return Result.failure(IllegalArgumentException("You can only manage your assigned branch stock"))
        }
        _inventory.value = _inventory.value.filterNot { it.id == stock.id }
        _availability.value = _availability.value.filterNot { it.branchId == stock.branchId && it.foodId == stock.foodId }
        return try {
            val db = firestore
            if (db != null) {
                val batch = db.batch()
                batch.delete(db.collection("inventory").document(stock.id))
                batch.delete(db.collection("branchMenuAvailability").document(stock.id))
                batch.commit().remote()
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Could not remove this stock record from the cloud."))
        }
    }

    private fun startCloud(user: UserProfile) {
        val db = firestore ?: return
        val role = user.role
        if (branchesListener == null) {
            branchesListener = db.collection("branches").addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val cloud = snapshot?.documents?.mapNotNull { it.toBranchOrNull() }.orEmpty()
                if (cloud.isEmpty() && role == UserRole.ADMIN && !seededDefaults) {
                    seededDefaults = true
                    val batch = db.batch()
                    defaultBranches().forEach { branch -> batch.set(db.collection("branches").document(branch.id), branch.toMap()) }
                    batch.commit().addOnFailureListener { seededDefaults = false }
                }
                _branches.value = if (cloud.isEmpty()) defaultBranches() else cloud.sortedBy { it.name }
                watchInventory(db, user)
            }
        }
        watchInventory(db, user)
    }

    private fun watchInventory(db: FirebaseFirestore, user: UserProfile) {
        val role = user.role
        val customerAddress = user.savedAddresses.firstOrNull { it.isDefault } ?: user.savedAddresses.firstOrNull()
        val customerBranchId = customerAddress?.latitude?.let { latitude ->
            customerAddress.longitude?.let { longitude -> nearest(latitude, longitude)?.id }
        } ?: Branch.DEFAULT_ID
        val inventoryBranchId = if (role == UserRole.STAFF) user.branchId.orEmpty() else customerBranchId
        val key = if (role == UserRole.ADMIN) "ADMIN" else if (role == UserRole.CUSTOMER) "CUSTOMER:ALL" else if (inventoryBranchId.isBlank()) "STAFF:none" else "STAFF:$inventoryBranchId"
        if (inventoryListenKey != key) {
            inventoryListener?.remove()
            inventoryListener = null
            inventoryListenKey = key
            if (key == "STAFF:none") {
                _inventory.value = emptyList()
                return
            }
            if (role == UserRole.CUSTOMER) {
                inventoryListener = db.collection("branchMenuAvailability").addSnapshotListener { snapshot, error ->
                    if (error == null) _availability.value = snapshot?.documents?.mapNotNull { it.toBranchAvailabilityOrNull() }.orEmpty()
                }
            } else {
                val base = db.collection("inventory")
                val query = if (role == UserRole.ADMIN) base else base.whereEqualTo("branchId", inventoryBranchId)
                inventoryListener = query.addSnapshotListener { snapshot, error ->
                    if (error == null) _inventory.value = snapshot?.documents?.mapNotNull { it.toInventoryOrNull() }.orEmpty()
                }
            }
        }
    }

    private fun stopCloud() {
        branchesListener?.remove()
        inventoryListener?.remove()
        branchesListener = null
        inventoryListener = null
        inventoryListenKey = null
    }

    private fun defaultBranches() = listOf(
        Branch(Branch.DEFAULT_ID, "New Ashok Nagar", "D-223/11, Block D, New Ashok Nagar, New Delhi, Delhi, 110096", KitchenDelivery.LATITUDE, KitchenDelivery.LONGITUDE),
        Branch(
            id = Branch.SIDDHARTH_ID,
            name = "Siddharth Vihar",
            address = "PLOT NO.16 SECTOR 7, Makanpur, Siddharth Vihar, Indirapuram, Ghaziabad, Uttar Pradesh 201009",
            latitude = 28.6556975,
            longitude = 77.4005398,
            deliveryRadiusKm = 5.0,
            isActive = true,
        ),
    )
}

data class CachedCustomerLocation(
    val latitude: Double,
    val longitude: Double,
    val savedAtMillis: Long,
    val isDeviceLocation: Boolean = true,
)
