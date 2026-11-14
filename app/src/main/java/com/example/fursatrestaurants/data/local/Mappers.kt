package com.example.fursatrestaurants.data.local

import com.example.fursatrestaurants.data.model.Addon
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.OrderLine
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.StoredCartLine
import com.example.fursatrestaurants.data.model.UserProfile
import com.example.fursatrestaurants.data.model.UserRole
import com.google.firebase.firestore.DocumentSnapshot
import org.json.JSONArray
import org.json.JSONObject

fun UserProfile.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("email", email)
    .put("phone", phone)
    .put("address", address)
    .put("role", role.name)

fun JSONObject.toUser(): UserProfile = UserProfile(
    id = getString("id"),
    name = getString("name"),
    email = getString("email"),
    phone = optString("phone"),
    address = optString("address"),
    role = runCatching { UserRole.valueOf(getString("role")) }.getOrDefault(UserRole.CUSTOMER),
)

fun UserProfile.toMap(): Map<String, Any> = mapOf(
    "name" to name,
    "email" to email,
    "phone" to phone,
    "address" to address,
    "role" to role.name,
)

fun Addon.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("price", price)

fun JSONObject.toAddon(): Addon = Addon(getString("id"), getString("name"), getDouble("price"))

fun Category.toJson(): JSONObject = JSONObject().put("id", id).put("name", name)

fun JSONObject.toCategory(): Category = Category(getString("id"), getString("name"))

fun Category.toMap(): Map<String, Any> = mapOf("name" to name)

fun FoodItem.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("description", description)
    .put("price", price)
    .put("rating", rating)
    .put("ratingCount", ratingCount)
    .put("categoryId", categoryId)
    .put("imageUrl", imageUrl)
    .put("available", isAvailable)
    .put("addons", JSONArray().apply { addons.forEach { put(it.toJson()) } })

fun JSONObject.toFood(): FoodItem = FoodItem(
    id = getString("id"),
    name = getString("name"),
    description = optString("description"),
    price = getDouble("price"),
    rating = optDouble("rating", 0.0),
    ratingCount = optInt("ratingCount"),
    categoryId = getString("categoryId"),
    imageUrl = optString("imageUrl"),
    addons = optJSONArray("addons").toAddons(),
    isAvailable = optBoolean("available", true),
)

fun FoodItem.toMap(): Map<String, Any> = mapOf(
    "name" to name,
    "description" to description,
    "price" to price,
    "rating" to rating,
    "ratingCount" to ratingCount,
    "categoryId" to categoryId,
    "imageUrl" to imageUrl,
    "available" to isAvailable,
    "addons" to addons.map { mapOf("id" to it.id, "name" to it.name, "price" to it.price) },
)

fun OrderLine.toJson(): JSONObject = JSONObject()
    .put("foodId", foodId)
    .put("name", name)
    .put("quantity", quantity)
    .put("unitPrice", unitPrice)
    .put("addonSummary", addonSummary)
    .put("lineTotal", lineTotal)

fun JSONObject.toOrderLine(): OrderLine = OrderLine(
    foodId = optString("foodId"),
    name = getString("name"),
    quantity = getInt("quantity"),
    unitPrice = getDouble("unitPrice"),
    addonSummary = optString("addonSummary"),
    lineTotal = getDouble("lineTotal"),
)

fun OrderLine.toMap(): Map<String, Any> = mapOf(
    "foodId" to foodId,
    "name" to name,
    "quantity" to quantity,
    "unitPrice" to unitPrice,
    "addonSummary" to addonSummary,
    "lineTotal" to lineTotal,
)

fun Order.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("userId", userId)
    .put("customerName", customerName)
    .put("phone", phone)
    .put("address", address)
    .put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })
    .put("subtotal", subtotal)
    .put("tax", tax)
    .put("deliveryFee", deliveryFee)
    .put("total", total)
    .put("status", status.name)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)
    .put("paymentMethod", paymentMethod)
    .put("rating", rating ?: JSONObject.NULL)
    .put("feedback", feedback ?: JSONObject.NULL)
    .put("deliveryLatitude", deliveryLatitude ?: JSONObject.NULL)
    .put("deliveryLongitude", deliveryLongitude ?: JSONObject.NULL)

fun JSONObject.toOrder(): Order = Order(
    id = getString("id"),
    userId = getString("userId"),
    customerName = optString("customerName"),
    phone = optString("phone"),
    address = optString("address"),
    items = optJSONArray("items").toLines(),
    subtotal = getDouble("subtotal"),
    tax = optDouble("tax"),
    deliveryFee = optDouble("deliveryFee"),
    total = getDouble("total"),
    status = OrderStatus.valueOf(getString("status")),
    createdAt = getLong("createdAt"),
    updatedAt = optLong("updatedAt", getLong("createdAt")),
    paymentMethod = optString("paymentMethod", Order.PAY_ON_DELIVERY),
    rating = if (isNull("rating")) null else optInt("rating").takeIf { it in 1..5 },
    feedback = if (isNull("feedback")) null else optString("feedback").ifBlank { null },
    deliveryLatitude = if (has("deliveryLatitude") && !isNull("deliveryLatitude")) optDouble("deliveryLatitude") else null,
    deliveryLongitude = if (has("deliveryLongitude") && !isNull("deliveryLongitude")) optDouble("deliveryLongitude") else null,
)

fun Order.toMap(): Map<String, Any> {
    val map = mutableMapOf<String, Any>(
        "userId" to userId,
        "customerName" to customerName,
        "phone" to phone,
        "address" to address,
        "items" to items.map { it.toMap() },
        "subtotal" to subtotal,
        "tax" to tax,
        "deliveryFee" to deliveryFee,
        "total" to total,
        "status" to status.name,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
        "paymentMethod" to paymentMethod,
    )
    rating?.let { map["rating"] = it }
    feedback?.let { map["feedback"] = it }
    deliveryLatitude?.let { map["deliveryLatitude"] = it }
    deliveryLongitude?.let { map["deliveryLongitude"] = it }
    return map
}

fun StoredCartLine.toJson(): JSONObject = JSONObject()
    .put("foodId", foodId)
    .put("quantity", quantity)
    .put("addons", JSONArray().apply { addonIds.forEach { put(it) } })

fun JSONObject.toCartLine(): StoredCartLine {
    val array = optJSONArray("addons")
    val ids = buildList {
        if (array != null) {
            for (index in 0 until array.length()) add(array.getString(index))
        }
    }
    return StoredCartLine(getString("foodId"), getInt("quantity"), ids)
}

fun JSONArray.toUsers(): List<UserProfile> = mapObjects { it.toUser() }

fun JSONArray.toFoods(): List<FoodItem> = mapObjects { it.toFood() }

fun JSONArray.toCategories(): List<Category> = mapObjects { it.toCategory() }

fun JSONArray.toOrders(): List<Order> = mapObjects { it.toOrder() }

fun JSONArray.toCartLines(): List<StoredCartLine> = mapObjects { it.toCartLine() }

fun List<UserProfile>.toUserArray(): JSONArray = JSONArray().apply { forEach { put(it.toJson()) } }

fun List<FoodItem>.toFoodArray(): JSONArray = JSONArray().apply { forEach { put(it.toJson()) } }

fun List<Category>.toCategoryArray(): JSONArray = JSONArray().apply { forEach { put(it.toJson()) } }

fun List<Order>.toOrderArray(): JSONArray = JSONArray().apply { forEach { put(it.toJson()) } }

fun List<StoredCartLine>.toCartArray(): JSONArray = JSONArray().apply { forEach { put(it.toJson()) } }

fun DocumentSnapshot.toUserOrNull(): UserProfile? {
    val roleName = getString("role") ?: return null
    val role = runCatching { UserRole.valueOf(roleName) }.getOrNull() ?: return null
    val email = getString("email").orEmpty()
    return UserProfile(
        id = id,
        name = getString("name")?.ifBlank { null } ?: email.substringBefore("@").ifBlank { getString("phone").orEmpty() },
        email = email,
        phone = getString("phone").orEmpty(),
        address = getString("address").orEmpty(),
        role = role,
    )
}

fun DocumentSnapshot.toFoodOrNull(): FoodItem? {
    val name = getString("name") ?: return null
    val categoryId = getString("categoryId") ?: return null
    return FoodItem(
        id = id,
        name = name,
        description = getString("description").orEmpty(),
        price = get("price").asDouble(),
        rating = get("rating").asDouble(),
        ratingCount = get("ratingCount").asInt(),
        categoryId = categoryId,
        imageUrl = getString("imageUrl").orEmpty(),
        addons = (get("addons") as? List<*>)?.mapNotNull { it.toAddonOrNull() }.orEmpty(),
        isAvailable = if (contains("available")) getBoolean("available") == true else true,
    )
}

fun DocumentSnapshot.toCategoryOrNull(): Category? {
    val name = getString("name") ?: return null
    return Category(id, name)
}

fun DocumentSnapshot.toOrderOrNull(): Order? {
    val userId = getString("userId") ?: return null
    val status = runCatching { OrderStatus.valueOf(getString("status") ?: return null) }.getOrNull() ?: return null
    val createdAt = get("createdAt").asLong()
    val rating = get("rating").asIntOrNull()?.takeIf { it in 1..5 }
    return Order(
        id = id,
        userId = userId,
        customerName = getString("customerName").orEmpty(),
        phone = getString("phone").orEmpty(),
        address = getString("address").orEmpty(),
        items = (get("items") as? List<*>)?.mapNotNull { it.toOrderLineOrNull() }.orEmpty(),
        subtotal = get("subtotal").asDouble(),
        tax = get("tax").asDouble(),
        deliveryFee = get("deliveryFee").asDouble(),
        total = get("total").asDouble(),
        status = status,
        createdAt = createdAt,
        updatedAt = get("updatedAt").asLong(createdAt),
        paymentMethod = getString("paymentMethod") ?: Order.PAY_ON_DELIVERY,
        rating = rating,
        feedback = getString("feedback")?.ifBlank { null },
        deliveryLatitude = (get("deliveryLatitude") as? Number)?.toDouble(),
        deliveryLongitude = (get("deliveryLongitude") as? Number)?.toDouble(),
    )
}

private fun Any?.toAddonOrNull(): Addon? {
    val map = this as? Map<*, *> ?: return null
    val id = map["id"] as? String ?: return null
    val name = map["name"] as? String ?: return null
    return Addon(id, name, map["price"].asDouble())
}

private fun Any?.toOrderLineOrNull(): OrderLine? {
    val map = this as? Map<*, *> ?: return null
    val name = map["name"] as? String ?: return null
    return OrderLine(
        foodId = map["foodId"] as? String ?: "",
        name = name,
        quantity = map["quantity"].asInt(1),
        unitPrice = map["unitPrice"].asDouble(),
        addonSummary = map["addonSummary"] as? String ?: "",
        lineTotal = map["lineTotal"].asDouble(),
    )
}

private fun JSONArray?.toAddons(): List<Addon> = mapObjects { it.toAddon() }

private fun JSONArray?.toLines(): List<OrderLine> = mapObjects { it.toOrderLine() }

private fun <T> JSONArray?.mapObjects(parse: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return buildList {
        for (index in 0 until length()) add(parse(getJSONObject(index)))
    }
}

private fun Any?.asDouble(default: Double = 0.0): Double = when (this) {
    is Number -> toDouble()
    is String -> toDoubleOrNull() ?: default
    else -> default
}

private fun Any?.asInt(default: Int = 0): Int = when (this) {
    is Number -> toInt()
    is String -> toIntOrNull() ?: default
    else -> default
}

private fun Any?.asIntOrNull(): Int? = when (this) {
    is Number -> toInt()
    is String -> toIntOrNull()
    else -> null
}

private fun Any?.asLong(default: Long = 0L): Long = when (this) {
    is Number -> toLong()
    is String -> toLongOrNull() ?: default
    else -> default
}
