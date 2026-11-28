package com.example.fursatrestaurants.data.repo

import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.local.OutletMenuCatalog
import com.example.fursatrestaurants.data.local.SampleData
import com.example.fursatrestaurants.data.local.toCategoryOrNull
import com.example.fursatrestaurants.data.local.toFoodOrNull
import com.example.fursatrestaurants.data.local.toMap
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserRole
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
class MenuRepository(
    private val store: LocalStore,
    private val auth: AuthRepository,
    private val scope: CoroutineScope,
) {
    private val firestore: FirebaseFirestore? = if (FirebaseGate.ready) FirebaseFirestore.getInstance() else null
    private var foodListener: ListenerRegistration? = null
    private var categoryListener: ListenerRegistration? = null
    private var sawFoodSnapshot = false
    private var sawCategorySnapshot = false
    private var listenedUserId: String? = null

    private val _foods = MutableStateFlow(store.foods())
    val foods: StateFlow<List<FoodItem>> = _foods.asStateFlow()

    private val _categories = MutableStateFlow(store.categories())
    val categories: StateFlow<List<Category>> = _categories.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        if (FirebaseGate.ready) {
            scope.launch {
                auth.session.collect { state ->
                    val userId = (state as? Session.Ready)?.user?.id
                    if (userId == null) {
                        if (state is Session.SignedOut) stopCloud()
                        return@collect
                    }
                    if (userId == listenedUserId) return@collect
                    listenedUserId = userId
                    watchCloud()
                }
            }
        }
    }

    fun food(id: String): FoodItem? = foods.value.find { it.id == id }

    fun categoryName(id: String): String = categories.value.find { it.id == id }?.name ?: "Menu"

    suspend fun saveFood(food: FoodItem): Result<Unit> {
        if (auth.current()?.role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        val next = _foods.value.toMutableList()
        val index = next.indexOfFirst { it.id == food.id }
        if (index >= 0) next[index] = food else next.add(0, food)
        _foods.value = next
        store.saveFoods(next)
        if (!FirebaseGate.ready) return Result.success(Unit)
        return try {
            firestore?.collection("foods")?.document(food.id)?.set(food.toMap())?.remote()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Saved on this device, but the cloud update failed."))
        }
    }

    suspend fun deleteFood(foodId: String): Result<Unit> {
        if (auth.current()?.role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        val next = _foods.value.filter { it.id != foodId }
        _foods.value = next
        store.saveFoods(next)
        if (!FirebaseGate.ready) return Result.success(Unit)
        return try {
            firestore?.collection("foods")?.document(foodId)?.delete()?.remote()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Removed on this device, but the cloud update failed."))
        }
    }

    suspend fun saveCategory(category: Category): Result<Unit> {
        if (auth.current()?.role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        if (category.name.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a category name"))
        }
        if (_categories.value.any { it.name.equals(category.name, true) && it.id != category.id }) {
            return Result.failure(IllegalArgumentException("That category already exists"))
        }
        val next = _categories.value.toMutableList()
        val index = next.indexOfFirst { it.id == category.id }
        if (index >= 0) next[index] = category else next.add(category)
        _categories.value = next
        store.saveCategories(next)
        if (!FirebaseGate.ready) return Result.success(Unit)
        return try {
            firestore?.collection("categories")?.document(category.id)?.set(category.toMap())?.remote()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Saved on this device, but the cloud update failed."))
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        if (auth.current()?.role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        if (_foods.value.any { it.categoryId == categoryId }) {
            return Result.failure(IllegalArgumentException("Move or delete the dishes in this category first."))
        }
        val next = _categories.value.filter { it.id != categoryId }
        _categories.value = next
        store.saveCategories(next)
        if (!FirebaseGate.ready) return Result.success(Unit)
        return try {
            firestore?.collection("categories")?.document(categoryId)?.delete()?.remote()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Removed on this device, but the cloud update failed."))
        }
    }

    suspend fun publishSample(): Result<Unit> {
        if (auth.current()?.role != UserRole.ADMIN) {
            return Result.failure(IllegalArgumentException("Not allowed"))
        }
        _foods.value = SampleData.foods
        _categories.value = SampleData.categories
        store.saveFoods(SampleData.foods)
        store.saveCategories(SampleData.categories)
        _message.value = null
        val db = firestore ?: return Result.success(Unit)
        return try {
            val batch = db.batch()
            SampleData.categories.forEach { category ->
                batch.set(db.collection("categories").document(category.id), category.toMap())
            }
            SampleData.foods.forEach { food ->
                batch.set(db.collection("foods").document(food.id), food.toMap())
            }
            batch.commit().remote()
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException("Saved on this device, but publishing to the cloud failed."))
        }
    }

    /** Publishes both outlet catalogs while keeping older food documents for order history. */
    suspend fun publishOutletMenus(): Result<Int> {
        if (auth.current()?.role != UserRole.ADMIN) return Result.failure(IllegalArgumentException("Not allowed"))
        val catalogIds = OutletMenuCatalog.foods.map { it.id }.toSet()
        return try {
            val db = firestore
            val oldDocs = db?.collection("foods")?.get()?.remote()?.documents.orEmpty()
            val nextFoods = oldDocs.mapNotNull { it.toFoodOrNull() }
                .filterNot { it.id in catalogIds }
                .map { it.copy(isAvailable = false) } + OutletMenuCatalog.foods
            val nextCategories = OutletMenuCatalog.categories
            if (db != null) {
                val staleCategories = db.collection("categories").get().remote().documents
                    .filterNot { doc -> nextCategories.any { it.id == doc.id } }
                val writes = oldDocs.size + OutletMenuCatalog.foods.size + nextCategories.size + staleCategories.size
                require(writes <= 500) { "Menu is too large for one safe publish. Contact support." }
                val batch = db.batch()
                oldDocs.filterNot { it.id in catalogIds }.forEach { doc -> batch.update(doc.reference, "available", false) }
                OutletMenuCatalog.categories.forEach { category -> batch.set(db.collection("categories").document(category.id), category.toMap()) }
                staleCategories.forEach { batch.delete(it.reference) }
                OutletMenuCatalog.foods.forEach { food -> batch.set(db.collection("foods").document(food.id), food.toMap()) }
                batch.commit().remote()
            }
            _foods.value = nextFoods
            _categories.value = nextCategories
            store.saveFoods(nextFoods)
            store.saveCategories(nextCategories)
            _message.value = null
            Result.success(OutletMenuCatalog.foods.size)
        } catch (error: Exception) {
            Result.failure(IllegalStateException(error.message ?: "Could not publish outlet menus"))
        }
    }

    /** Adds optimized catalog photos to already-published menu documents without replacing prices or availability. */
    suspend fun addOutletMenuPhotos(): Result<Int> {
        if (auth.current()?.role != UserRole.ADMIN) return Result.failure(IllegalArgumentException("Not allowed"))
        val imageById = OutletMenuCatalog.foods.associate { it.id to it.imageUrl }
        return try {
            val db = firestore
            val docs = db?.collection("foods")?.get()?.remote()?.documents.orEmpty()
            val photoDocs = docs.filter { it.id in imageById }
            if (db != null && photoDocs.isEmpty()) {
                return Result.failure(IllegalStateException("No published outlet menu dishes were found. Publish the outlet menus first."))
            }
            if (db == null && _foods.value.none { it.id in imageById }) {
                return Result.failure(IllegalStateException("No published outlet menu dishes were found. Publish the outlet menus first."))
            }
            if (db != null) {
                photoDocs.chunked(450).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { doc -> batch.update(doc.reference, "imageUrl", imageById.getValue(doc.id)) }
                    batch.commit().remote()
                }
            }
            val next = _foods.value.map { food -> imageById[food.id]?.let { image -> food.copy(imageUrl = image) } ?: food }
            _foods.value = next
            store.saveFoods(next)
            Result.success(if (db == null) next.count { it.id in imageById } else photoDocs.size)
        } catch (error: Exception) {
            Result.failure(IllegalStateException(error.message ?: "Could not add menu photos"))
        }
    }

    private fun stopCloud() {
        foodListener?.remove()
        categoryListener?.remove()
        foodListener = null
        categoryListener = null
        listenedUserId = null
        sawFoodSnapshot = false
        sawCategorySnapshot = false
        _loading.value = false
    }

    private fun watchCloud() {
        val db = firestore ?: return
        foodListener?.remove()
        categoryListener?.remove()
        _message.value = null
        _loading.value = true
        foodListener = db.collection("foods").addSnapshotListener { snap, error ->
            if (error != null) {
                _loading.value = false
                _message.value = "Showing the saved menu. Live updates are unavailable."
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull { it.toFoodOrNull() }.orEmpty()
            if (list.isEmpty() && !sawFoodSnapshot) {
                if (_foods.value.isEmpty()) _foods.value = SampleData.foods
                _message.value = "The cloud menu is empty. Showing the sample menu on this device."
            } else {
                _foods.value = list
                if (list.isNotEmpty()) store.saveFoods(list)
                if (list.isNotEmpty()) _message.value = null
            }
            sawFoodSnapshot = true
            _loading.value = false
        }
        categoryListener = db.collection("categories").addSnapshotListener { snap, error ->
            if (error != null) return@addSnapshotListener
            val list = snap?.documents?.mapNotNull { it.toCategoryOrNull() }.orEmpty()
            if (list.isEmpty() && !sawCategorySnapshot) {
                if (_categories.value.isEmpty()) _categories.value = SampleData.categories
            } else if (list.isNotEmpty()) {
                _categories.value = list
                store.saveCategories(list)
            } else if (sawCategorySnapshot) {
                _categories.value = emptyList()
            }
            sawCategorySnapshot = true
        }
    }
}
