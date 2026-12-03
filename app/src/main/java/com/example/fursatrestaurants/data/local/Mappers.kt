package com.example.fursatrestaurants.data.local

import com.example.fursatrestaurants.data.model.Addon
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.Branch
import com.example.fursatrestaurants.data.model.BranchMenuAvailability
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.InventoryStock
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.OrderLine
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.PriceOption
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
    .put("dateOfBirth", dateOfBirth)
    .put("profileSetupComplete", profileSetupComplete)
    .put("role", role.name)
    .put("branchId", branchId ?: JSONObject.NULL)
    .put("savedAddresses", JSONArray().apply { savedAddresses.forEach { put(it.toJson()) } })

fun JSONObject.toUser(): UserProfile = UserProfile(
    id = getString("id"),
    name = getString("name"),
    email = getString("email"),
    phone = optString("phone"),
    address = optString("address"),
    role = runCatching { UserRole.valueOf(getString("role")) }.getOrDefault(UserRole.CUSTOMER),
    savedAddresses = optJSONArray("savedAddresses").toDeliveryAddresses(),
    branchId = optString("branchId").ifBlank { null },
    dateOfBirth = optString("dateOfBirth"),
    profileSetupComplete = optBoolean("profileSetupComplete", true),
)

fun UserProfile.toMap(): Map<String, Any> = buildMap {
    put("name", name)
    put("email", email)
    put("phone", phone)
    put("address", address)
    put("dateOfBirth", dateOfBirth)
    put("profileSetupComplete", profileSetupComplete)
    put("role", role.name)
    put("savedAddresses", savedAddresses.map { it.toMap() })
    branchId?.let { put("branchId", it) }
}

fun DeliveryAddress.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("label", label)
    .put("recipientName", recipientName)
    .put("phone", phone)
    .put("streetAddress", streetAddress)
    .put("area", area)
    .put("apartment", apartment)
    .put("postalCode", postalCode)
    .put("city", city)
    .put("state", state)
    .put("instructions", instructions)
    .put("mapsLink", mapsLink)
    .put("isDefault", isDefault)
    .put("latitude", latitude ?: JSONObject.NULL)
    .put("longitude", longitude ?: JSONObject.NULL)

fun JSONObject.toDeliveryAddress(): DeliveryAddress = DeliveryAddress(
    id = optString("id"),
    label = optString("label", "Home"),
    recipientName = optString("recipientName"),
    phone = optString("phone"),
    streetAddress = optString("streetAddress"),
    area = optString("area"),
    apartment = optString("apartment"),
    postalCode = optString("postalCode"),
    city = optString("city"),
    state = optString("state"),
    instructions = optString("instructions"),
    mapsLink = optString("mapsLink"),
    isDefault = optBoolean("isDefault"),
    latitude = if (has("latitude") && !isNull("latitude")) optDouble("latitude") else null,
    longitude = if (has("longitude") && !isNull("longitude")) optDouble("longitude") else null,
)

fun DeliveryAddress.toMap(): Map<String, Any> = buildMap {
    put("id", id)
    put("label", label)
    put("recipientName", recipientName)
    put("phone", phone)
    put("streetAddress", streetAddress)
    put("area", area)
    put("apartment", apartment)
    put("postalCode", postalCode)
    put("city", city)
    put("state", state)
    put("instructions", instructions)
    put("mapsLink", mapsLink)
    put("isDefault", isDefault)
    latitude?.let { put("latitude", it) }
    longitude?.let { put("longitude", it) }
}

fun Addon.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("name", name)
    .put("price", price)

fun JSONObject.toAddon(): Addon = Addon(getString("id"), getString("name"), getDouble("price"))

private fun JSONObject.toPriceOption(): PriceOption = PriceOption(getString("id"), getString("label"), getDouble("price"))

private fun JSONArray?.toPriceOptions(): List<PriceOption> = this?.let { array ->
    buildList { for (index in 0 until array.length()) runCatching { add(array.getJSONObject(index).toPriceOption()) } }
}.orEmpty()

fun Category.toJson(): JSONObject = JSONObject().put("id", id).put("name", name)

fun JSONObject.toCategory(): Category = Category(getString("id"), getString("name"))

fun Category.toMap(): Map<String, Any> = mapOf("name" to name)

fun Branch.toMap(): Map<String, Any> = buildMap {
    put("name", name)
    put("address", address)
    latitude?.let { put("latitude", it) }
    longitude?.let { put("longitude", it) }
    put("deliveryRadiusKm", deliveryRadiusKm)
    put("active", isActive)
}

fun DocumentSnapshot.toBranchOrNull(): Branch? {
    val name = getString("name") ?: return null
    return Branch(
        id = id,
        name = name,
        address = getString("address").orEmpty(),
        latitude = (get("latitude") as? Number)?.toDouble(),
        longitude = (get("longitude") as? Number)?.toDouble(),
        deliveryRadiusKm = (get("deliveryRadiusKm") as? Number)?.toDouble() ?: 5.0,
        isActive = getBoolean("active") ?: true,
    )
}

fun InventoryStock.toMap(): Map<String, Any> = mapOf(
    "branchId" to branchId,
    "foodId" to foodId,
    "availablePortions" to availablePortions,
    "lowStockThreshold" to lowStockThreshold,
    "updatedAt" to updatedAt,
)

fun DocumentSnapshot.toInventoryOrNull(): InventoryStock? {
    val branchId = getString("branchId") ?: return null
    val foodId = getString("foodId") ?: return null
    return InventoryStock(
        id = id,
        branchId = branchId,
        foodId = foodId,
        availablePortions = getLong("availablePortions")?.toInt() ?: 0,
        lowStockThreshold = getLong("lowStockThreshold")?.toInt() ?: 0,
        updatedAt = getLong("updatedAt") ?: 0L,
    )
}

fun DocumentSnapshot.toBranchAvailabilityOrNull(): BranchMenuAvailability? {
    val branchId = getString("branchId") ?: return null
    val foodId = getString("foodId") ?: return null
    return BranchMenuAvailability(branchId, foodId, getBoolean("available") ?: true)
}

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
    .put("cookTimeMinutes", cookTimeMinutes)
    .put("vegetarian", isVegetarian)
    .put("branchIds", JSONArray(branchIds))
    .put("priceOptions", JSONArray().apply { priceOptions.forEach { put(JSONObject().put("id", it.id).put("label", it.label).put("price", it.price)) } })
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
    cookTimeMinutes = optInt("cookTimeMinutes", 20).coerceIn(1, 240),
    isVegetarian = optBoolean("vegetarian", true),
    branchIds = optJSONArray("branchIds")?.toStringList()?.ifEmpty { listOf(Branch.DEFAULT_ID) } ?: listOf(Branch.DEFAULT_ID),
    priceOptions = optJSONArray("priceOptions").toPriceOptions(),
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
    "cookTimeMinutes" to cookTimeMinutes,
    "vegetarian" to isVegetarian,
    "branchIds" to branchIds,
    "priceOptions" to priceOptions.map { mapOf("id" to it.id, "label" to it.label, "price" to it.price) },
    "addons" to addons.map { mapOf("id" to it.id, "name" to it.name, "price" to it.price) },
)

fun OrderLine.toJson(): JSONObject = JSONObject()
    .put("foodId", foodId)
    .put("name", name)
    .put("quantity", quantity)
    .put("unitPrice", unitPrice)
    .put("addonSummary", addonSummary)
    .put("lineTotal", lineTotal)
    .put("cookTimeMinutes", cookTimeMinutes)
    .put("addonIds", JSONArray(addonIds))
    .put("priceOptionLabel", priceOptionLabel)

fun JSONObject.toOrderLine(): OrderLine = OrderLine(
    foodId = optString("foodId"),
    name = getString("name"),
    quantity = getInt("quantity"),
    unitPrice = getDouble("unitPrice"),
    addonSummary = optString("addonSummary"),
    lineTotal = getDouble("lineTotal"),
    cookTimeMinutes = optInt("cookTimeMinutes", 20).coerceIn(1, 240),
    addonIds = optJSONArray("addonIds")?.toStringList().orEmpty(),
    priceOptionLabel = optString("priceOptionLabel"),
)

fun OrderLine.toMap(): Map<String, Any> = mapOf(
    "foodId" to foodId,
    "name" to name,
    "quantity" to quantity,
    "unitPrice" to unitPrice,
    "addonSummary" to addonSummary,
    "lineTotal" to lineTotal,
    "cookTimeMinutes" to cookTimeMinutes,
    "addonIds" to addonIds,
    "priceOptionLabel" to priceOptionLabel,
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
    .put("discountAmount", discountAmount)
    .put("appliedOffer", appliedOffer ?: JSONObject.NULL)
    .put("status", status.name)
    .put("createdAt", createdAt)
    .put("updatedAt", updatedAt)
    .put("paymentMethod", paymentMethod)
    .put("paymentStatus", paymentStatus)
    .put("rating", rating ?: JSONObject.NULL)
    .put("feedback", feedback ?: JSONObject.NULL)
    .put("deliveryLatitude", deliveryLatitude ?: JSONObject.NULL)
    .put("deliveryLongitude", deliveryLongitude ?: JSONObject.NULL)
    .put("deliveryMapsLink", deliveryMapsLink ?: JSONObject.NULL)
    .put("estimatedPrepMinutes", estimatedPrepMinutes ?: JSONObject.NULL)
    .put("distanceKm", distanceKm ?: JSONObject.NULL)
    .put("estimatedDeliveryMinutes", estimatedDeliveryMinutes ?: JSONObject.NULL)
    .put("estimatedArrivalAt", estimatedArrivalAt ?: JSONObject.NULL)
    .put("rejectionReason", rejectionReason ?: JSONObject.NULL)
    .put("branchId", branchId)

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
    discountAmount = optDouble("discountAmount"),
    appliedOffer = if (has("appliedOffer") && !isNull("appliedOffer")) optString("appliedOffer").ifBlank { null } else null,
    status = OrderStatus.valueOf(getString("status")),
    createdAt = getLong("createdAt"),
    updatedAt = optLong("updatedAt", getLong("createdAt")),
    paymentMethod = optString("paymentMethod", Order.PAY_ON_DELIVERY),
    paymentStatus = optString(
        "paymentStatus",
        if (optString("paymentMethod", Order.PAY_ON_DELIVERY) == Order.PAY_ON_DELIVERY) Order.PAYMENT_UNPAID else Order.PAYMENT_PENDING,
    ),
    rating = if (isNull("rating")) null else optInt("rating").takeIf { it in 1..5 },
    feedback = if (isNull("feedback")) null else optString("feedback").ifBlank { null },
    deliveryLatitude = if (has("deliveryLatitude") && !isNull("deliveryLatitude")) optDouble("deliveryLatitude") else null,
    deliveryLongitude = if (has("deliveryLongitude") && !isNull("deliveryLongitude")) optDouble("deliveryLongitude") else null,
    deliveryMapsLink = if (has("deliveryMapsLink") && !isNull("deliveryMapsLink")) optString("deliveryMapsLink") else null,
    estimatedPrepMinutes = if (has("estimatedPrepMinutes") && !isNull("estimatedPrepMinutes")) optInt("estimatedPrepMinutes") else null,
    distanceKm = if (has("distanceKm") && !isNull("distanceKm")) optDouble("distanceKm") else null,
    estimatedDeliveryMinutes = if (has("estimatedDeliveryMinutes") && !isNull("estimatedDeliveryMinutes")) optInt("estimatedDeliveryMinutes") else null,
    estimatedArrivalAt = if (has("estimatedArrivalAt") && !isNull("estimatedArrivalAt")) optLong("estimatedArrivalAt") else null,
    rejectionReason = if (has("rejectionReason") && !isNull("rejectionReason")) optString("rejectionReason").ifBlank { null } else null,
    branchId = optString("branchId", Branch.DEFAULT_ID).ifBlank { Branch.DEFAULT_ID },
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
        "discountAmount" to discountAmount,
        "status" to status.name,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
        "paymentMethod" to paymentMethod,
        "paymentStatus" to paymentStatus,
    )
    rating?.let { map["rating"] = it }
    feedback?.let { map["feedback"] = it }
    deliveryLatitude?.let { map["deliveryLatitude"] = it }
    deliveryLongitude?.let { map["deliveryLongitude"] = it }
    deliveryMapsLink?.let { map["deliveryMapsLink"] = it }
    estimatedPrepMinutes?.let { map["estimatedPrepMinutes"] = it }
    distanceKm?.let { map["distanceKm"] = it }
    estimatedDeliveryMinutes?.let { map["estimatedDeliveryMinutes"] = it }
    estimatedArrivalAt?.let { map["estimatedArrivalAt"] = it }
    rejectionReason?.let { map["rejectionReason"] = it }
    appliedOffer?.let { map["appliedOffer"] = it }
    map["branchId"] = branchId
    return map
}

fun StoredCartLine.toJson(): JSONObject = JSONObject()
    .put("foodId", foodId)
    .put("quantity", quantity)
    .put("priceOptionId", priceOptionId)
    .put("addons", JSONArray().apply { addonIds.forEach { put(it) } })

fun JSONObject.toCartLine(): StoredCartLine {
    val array = optJSONArray("addons")
    val ids = buildList {
        if (array != null) {
            for (index in 0 until array.length()) add(array.getString(index))
        }
    }
    return StoredCartLine(getString("foodId"), getInt("quantity"), ids, optString("priceOptionId"))
}

fun JSONArray.toUsers(): List<UserProfile> = mapObjects { it.toUser() }

fun JSONArray?.toDeliveryAddresses(): List<DeliveryAddress> = this?.let { array ->
    buildList {
        for (index in 0 until array.length()) {
            runCatching { array.getJSONObject(index).toDeliveryAddress() }.getOrNull()?.let(::add)
        }
    }
}.orEmpty()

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
        savedAddresses = (get("savedAddresses") as? List<*>)?.mapNotNull { it.toDeliveryAddressOrNull() }.orEmpty(),
        branchId = getString("branchId"),
        dateOfBirth = getString("dateOfBirth").orEmpty(),
        profileSetupComplete = getBoolean("profileSetupComplete") ?: true,
    )
}

private fun Any?.toDeliveryAddressOrNull(): DeliveryAddress? {
    val map = this as? Map<*, *> ?: return null
    val id = map["id"] as? String ?: return null
    return DeliveryAddress(
        id = id,
        label = map["label"] as? String ?: "Home",
        recipientName = map["recipientName"] as? String ?: "",
        phone = map["phone"] as? String ?: "",
        streetAddress = map["streetAddress"] as? String ?: "",
        area = map["area"] as? String ?: "",
        apartment = map["apartment"] as? String ?: "",
        postalCode = map["postalCode"] as? String ?: "",
        city = map["city"] as? String ?: "",
        state = map["state"] as? String ?: "",
        instructions = map["instructions"] as? String ?: "",
        mapsLink = map["mapsLink"] as? String ?: "",
        isDefault = map["isDefault"] as? Boolean ?: false,
        latitude = (map["latitude"] as? Number)?.toDouble(),
        longitude = (map["longitude"] as? Number)?.toDouble(),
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
        cookTimeMinutes = get("cookTimeMinutes").asInt(20).coerceIn(1, 240),
        isVegetarian = getBoolean("vegetarian") ?: true,
        branchIds = (get("branchIds") as? List<*>)?.filterIsInstance<String>()?.ifEmpty { listOf(Branch.DEFAULT_ID) } ?: listOf(Branch.DEFAULT_ID),
        priceOptions = (get("priceOptions") as? List<*>)?.mapNotNull { it.toPriceOptionOrNull() }.orEmpty(),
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
        discountAmount = get("discountAmount").asDouble(),
        appliedOffer = getString("appliedOffer"),
        status = status,
        createdAt = createdAt,
        updatedAt = get("updatedAt").asLong(createdAt),
        paymentMethod = getString("paymentMethod") ?: Order.PAY_ON_DELIVERY,
        paymentStatus = getString("paymentStatus") ?: if (getString("paymentMethod") == Order.PAY_ON_DELIVERY || getString("paymentMethod") == null) {
            Order.PAYMENT_UNPAID
        } else {
            Order.PAYMENT_PENDING
        },
        rating = rating,
        feedback = getString("feedback")?.ifBlank { null },
        deliveryLatitude = (get("deliveryLatitude") as? Number)?.toDouble(),
        deliveryLongitude = (get("deliveryLongitude") as? Number)?.toDouble(),
        deliveryMapsLink = getString("deliveryMapsLink"),
        estimatedPrepMinutes = get("estimatedPrepMinutes").asIntOrNull(),
        distanceKm = (get("distanceKm") as? Number)?.toDouble(),
        estimatedDeliveryMinutes = get("estimatedDeliveryMinutes").asIntOrNull(),
        estimatedArrivalAt = get("estimatedArrivalAt").asLongOrNull(),
        rejectionReason = getString("rejectionReason")?.ifBlank { null },
        branchId = getString("branchId") ?: Branch.DEFAULT_ID,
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
        cookTimeMinutes = map["cookTimeMinutes"].asInt(20).coerceIn(1, 240),
        addonIds = (map["addonIds"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
        priceOptionLabel = map["priceOptionLabel"] as? String ?: "",
    )
}

private fun Any?.toPriceOptionOrNull(): PriceOption? {
    val map = this as? Map<*, *> ?: return null
    val id = map["id"] as? String ?: return null
    val label = map["label"] as? String ?: return null
    val price = (map["price"] as? Number)?.toDouble() ?: return null
    return PriceOption(id, label, price)
}

private fun JSONArray?.toAddons(): List<Addon> = mapObjects { it.toAddon() }

private fun JSONArray.toStringList(): List<String> = buildList {
    for (index in 0 until length()) optString(index).takeIf { it.isNotBlank() }?.let(::add)
}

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

private fun Any?.asLongOrNull(): Long? = when (this) {
    is Number -> toLong()
    is String -> toLongOrNull()
    else -> null
}
