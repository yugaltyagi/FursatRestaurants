package com.example.fursatrestaurants.data.local

import android.content.Context
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.StoredCartLine
import com.example.fursatrestaurants.data.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

class LocalStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    init {
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            seed()
        }
    }

    fun users(): List<UserProfile> = read(KEY_USERS) { it.toUsers() }.orEmpty()

    fun saveUsers(users: List<UserProfile>) {
        prefs.edit().putString(KEY_USERS, users.toUserArray().toString()).apply()
    }

    fun passwordHash(email: String): String? {
        val raw = prefs.getString(KEY_PASSWORDS, null) ?: return null
        return runCatching { JSONObject(raw).optString(email.lowercase()).ifBlank { null } }.getOrNull()
    }

    fun savePassword(email: String, hash: String) {
        val obj = runCatching { JSONObject(prefs.getString(KEY_PASSWORDS, null) ?: "{}") }.getOrDefault(JSONObject())
        obj.put(email.lowercase(), hash)
        prefs.edit().putString(KEY_PASSWORDS, obj.toString()).apply()
    }

    fun sessionUserId(): String? = prefs.getString(KEY_SESSION, null)

    fun setSession(userId: String?) {
        prefs.edit().putString(KEY_SESSION, userId).apply()
    }

    fun foods(): List<FoodItem> = read(KEY_FOODS) { it.toFoods() } ?: SampleData.foods

    fun saveFoods(foods: List<FoodItem>) {
        prefs.edit().putString(KEY_FOODS, foods.toFoodArray().toString()).apply()
    }

    fun categories(): List<Category> = read(KEY_CATEGORIES) { it.toCategories() } ?: SampleData.categories

    fun saveCategories(categories: List<Category>) {
        prefs.edit().putString(KEY_CATEGORIES, categories.toCategoryArray().toString()).apply()
    }

    fun orders(): List<Order> = read(KEY_ORDERS) { it.toOrders() }.orEmpty()

    fun saveOrders(orders: List<Order>) {
        prefs.edit().putString(KEY_ORDERS, orders.toOrderArray().toString()).apply()
    }

    fun cartLines(): List<StoredCartLine> = read(KEY_CART) { it.toCartLines() }.orEmpty()

    fun saveCart(lines: List<StoredCartLine>) {
        prefs.edit().putString(KEY_CART, lines.toCartArray().toString()).apply()
    }

    fun cartOwner(): String? = prefs.getString(KEY_CART_OWNER, null)

    fun setCartOwner(userId: String?) {
        prefs.edit().putString(KEY_CART_OWNER, userId).apply()
    }

    private fun seed() {
        val editor = prefs.edit()
        editor.putString(KEY_USERS, SampleData.users.toUserArray().toString())
        editor.putString(KEY_PASSWORDS, JSONObject(SampleData.passwords).toString())
        editor.putString(KEY_FOODS, SampleData.foods.toFoodArray().toString())
        editor.putString(KEY_CATEGORIES, SampleData.categories.toCategoryArray().toString())
        editor.putString(KEY_ORDERS, SampleData.sampleOrders().toOrderArray().toString())
        editor.putString(KEY_CART, JSONArray().toString())
        editor.putBoolean(KEY_SEEDED, true)
        editor.apply()
    }

    private fun <T> read(key: String, parse: (JSONArray) -> T): T? {
        val raw = prefs.getString(key, null) ?: return null
        return runCatching { parse(JSONArray(raw)) }.getOrNull()
    }

    private companion object {
        const val FILE = "fursat_store"
        const val KEY_SEEDED = "seeded"
        const val KEY_USERS = "users"
        const val KEY_PASSWORDS = "passwords"
        const val KEY_SESSION = "session"
        const val KEY_FOODS = "foods"
        const val KEY_CATEGORIES = "categories"
        const val KEY_ORDERS = "orders"
        const val KEY_CART = "cart"
        const val KEY_CART_OWNER = "cart_owner"
    }
}
