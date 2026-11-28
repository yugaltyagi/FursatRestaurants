package com.example.fursatrestaurants.data.repo

import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.model.Addon
import com.example.fursatrestaurants.data.model.CartItem
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.StoredCartLine
import com.example.fursatrestaurants.util.Pricing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CartRepository(
    private val store: LocalStore,
    private val menu: MenuRepository,
    auth: AuthRepository,
    scope: CoroutineScope,
) {
    private val _lines = MutableStateFlow(store.cartLines())

    val items: StateFlow<List<CartItem>> = combine(_lines, menu.foods) { lines, foods ->
        mapLines(lines, foods)
    }.stateIn(scope, SharingStarted.Eagerly, mapLines(_lines.value, menu.foods.value))

    init {
        scope.launch {
            auth.session.collect { session ->
                val userId = (session as? Session.Ready)?.user?.id ?: return@collect
                if (store.cartOwner() != userId) {
                    store.setCartOwner(userId)
                    update(emptyList())
                }
            }
        }
    }

    fun currentItems(): List<CartItem> = mapLines(_lines.value, menu.foods.value)

    /** Returns false when the dish can't be ordered right now. */
    fun add(food: FoodItem, quantity: Int, addons: List<Addon>, optionId: String? = null): Boolean {
        if (quantity < 1 || !food.isAvailable) return false
        val option = food.priceOptions.firstOrNull { it.id == optionId }
            ?: food.priceOptions.singleOrNull()
            ?: if (food.priceOptions.isEmpty()) null else return false
        val addonIds = addons.map { it.id }.sorted()
        val lines = _lines.value.toMutableList()
        val selectedOptionId = option?.id.orEmpty()
        val index = lines.indexOfFirst { it.foodId == food.id && it.addonIds == addonIds && it.priceOptionId == selectedOptionId }
        if (index >= 0) {
            val existing = lines[index]
            lines[index] = existing.copy(quantity = (existing.quantity + quantity).coerceAtMost(MAX_QUANTITY))
        } else {
            lines.add(StoredCartLine(food.id, quantity.coerceAtMost(MAX_QUANTITY), addonIds, selectedOptionId))
        }
        update(lines)
        return true
    }

    fun setQuantity(key: String, quantity: Int) {
        if (quantity !in 1..MAX_QUANTITY) return
        val lines = _lines.value.map { line ->
            if (line.key == key) line.copy(quantity = quantity) else line
        }
        update(lines)
    }

    fun remove(key: String) {
        update(_lines.value.filter { it.key != key })
    }

    fun clear() {
        update(emptyList())
    }

    private fun update(lines: List<StoredCartLine>) {
        _lines.value = lines
        store.saveCart(lines)
    }

    private fun mapLines(lines: List<StoredCartLine>, foods: List<FoodItem>): List<CartItem> {
        return lines.mapNotNull { line ->
            val food = foods.find { it.id == line.foodId } ?: return@mapNotNull null
            val addons = food.addons.filter { it.id in line.addonIds }
            val option = food.priceOptions.firstOrNull { it.id == line.priceOptionId } ?: food.priceOptions.singleOrNull()
            val unit = Pricing.round2((option?.price ?: food.price) + addons.sumOf { it.price })
            CartItem(
                foodId = food.id,
                name = food.name,
                imageUrl = food.imageUrl,
                quantity = line.quantity,
                addonIds = line.addonIds,
                addonSummary = addons.joinToString { it.name },
                unitPrice = unit,
                lineTotal = Pricing.round2(unit * line.quantity),
                available = food.isAvailable,
                priceOptionId = option?.id.orEmpty(),
                priceOptionLabel = option?.label.orEmpty(),
            )
        }
    }

    companion object {
        const val MAX_QUANTITY = 20
    }
}
