package com.example.fursatrestaurants.data.model

enum class UserRole {
    CUSTOMER,
    STAFF,
    ADMIN,
}

data class UserProfile(
    val id: String,
    val name: String,
    val email: String,
    val phone: String,
    val address: String,
    val role: UserRole,
    val savedAddresses: List<DeliveryAddress> = emptyList(),
)

data class DeliveryAddress(
    val id: String,
    val label: String,
    val recipientName: String,
    val phone: String,
    val streetAddress: String,
    val area: String = "",
    val apartment: String = "",
    val postalCode: String = "",
    val city: String = "",
    val state: String = "",
    val instructions: String = "",
    val mapsLink: String = "",
    val isDefault: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val formattedAddress: String
        get() = listOf(streetAddress, apartment, area, postalCode, city, state)
            .map(String::trim)
            .filter(String::isNotEmpty)
            .joinToString(", ")
}

enum class OrderStatus(val label: String) {
    RECEIVED("Received"),
    PREPARING("Preparing"),
    READY("Ready"),
    OUT_FOR_DELIVERY("Out for delivery"),
    DELIVERED("Delivered"),
    REJECTED("Rejected"),
    ;

    fun next(): OrderStatus? = when (this) {
        RECEIVED -> PREPARING
        PREPARING -> READY
        READY -> OUT_FOR_DELIVERY
        OUT_FOR_DELIVERY -> DELIVERED
        DELIVERED, REJECTED -> null
    }

    val isTerminal: Boolean get() = this == DELIVERED || this == REJECTED
}

data class Addon(
    val id: String,
    val name: String,
    val price: Double,
)

data class Category(
    val id: String,
    val name: String,
)

data class FoodItem(
    val id: String,
    val name: String,
    val description: String,
    val price: Double,
    val rating: Double,
    val ratingCount: Int,
    val categoryId: String,
    val imageUrl: String,
    val addons: List<Addon> = emptyList(),
    val isAvailable: Boolean = true,
)

data class StoredCartLine(
    val foodId: String,
    val quantity: Int,
    val addonIds: List<String>,
) {
    val key: String get() = "$foodId:${addonIds.joinToString(",")}"
}

data class CartItem(
    val foodId: String,
    val name: String,
    val imageUrl: String,
    val quantity: Int,
    val addonIds: List<String>,
    val addonSummary: String,
    val unitPrice: Double,
    val lineTotal: Double,
    val available: Boolean = true,
) {
    val key: String get() = "$foodId:${addonIds.joinToString(",")}"
}

data class OrderLine(
    val foodId: String,
    val name: String,
    val quantity: Int,
    val unitPrice: Double,
    val addonSummary: String,
    val lineTotal: Double,
)

data class Order(
    val id: String,
    val userId: String,
    val customerName: String,
    val phone: String,
    val address: String,
    val items: List<OrderLine>,
    val subtotal: Double,
    val tax: Double,
    val deliveryFee: Double,
    val total: Double,
    val status: OrderStatus,
    val createdAt: Long,
    val updatedAt: Long = createdAt,
    val paymentMethod: String = PAY_ON_DELIVERY,
    val rating: Int? = null,
    val feedback: String? = null,
    val deliveryLatitude: Double? = null,
    val deliveryLongitude: Double? = null,
    val deliveryMapsLink: String? = null,
) {
    companion object {
        const val PAY_ON_DELIVERY = "Pay on delivery"
    }
}

sealed interface Session {
    data object Loading : Session

    data object SignedOut : Session

    data class Ready(val user: UserProfile) : Session
}
