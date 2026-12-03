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
    val branchId: String? = null,
    val dateOfBirth: String = "",
    val profileSetupComplete: Boolean = true,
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
    PAYMENT_PENDING("Payment pending"),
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
        PAYMENT_PENDING, DELIVERED, REJECTED -> null
    }

    val isTerminal: Boolean get() = this == DELIVERED || this == REJECTED
}

data class Addon(
    val id: String,
    val name: String,
    val price: Double,
)

data class PriceOption(
    val id: String,
    val label: String,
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
    val cookTimeMinutes: Int = 20,
    val branchIds: List<String> = listOf(Branch.DEFAULT_ID),
    val priceOptions: List<PriceOption> = emptyList(),
    val isVegetarian: Boolean = true,
)

data class Branch(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val deliveryRadiusKm: Double = 5.0,
    val isActive: Boolean = true,
) {
    val isConfigured: Boolean get() = latitude != null && longitude != null

    companion object {
        const val DEFAULT_ID = "ashok_nagar"
        const val SIDDHARTH_ID = "siddharth_vihar"
    }
}

data class InventoryStock(
    val id: String,
    val branchId: String,
    val foodId: String,
    val availablePortions: Int,
    val lowStockThreshold: Int,
    val updatedAt: Long,
)

data class BranchMenuAvailability(
    val branchId: String,
    val foodId: String,
    val isAvailable: Boolean,
)

data class StoredCartLine(
    val foodId: String,
    val quantity: Int,
    val addonIds: List<String>,
    val priceOptionId: String = "",
) {
    val key: String get() = "$foodId:$priceOptionId:${addonIds.joinToString(",")}"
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
    val priceOptionId: String = "",
    val priceOptionLabel: String = "",
) {
    val key: String get() = "$foodId:$priceOptionId:${addonIds.joinToString(",")}"
}

data class OrderLine(
    val foodId: String,
    val name: String,
    val quantity: Int,
    val unitPrice: Double,
    val addonSummary: String,
    val lineTotal: Double,
    val cookTimeMinutes: Int = 20,
    val addonIds: List<String> = emptyList(),
    val priceOptionLabel: String = "",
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
    val paymentStatus: String = if (paymentMethod == PAY_ON_DELIVERY) PAYMENT_UNPAID else PAYMENT_PENDING,
    val rating: Int? = null,
    val feedback: String? = null,
    val deliveryLatitude: Double? = null,
    val deliveryLongitude: Double? = null,
    val deliveryMapsLink: String? = null,
    val estimatedPrepMinutes: Int? = null,
    val distanceKm: Double? = null,
    val estimatedDeliveryMinutes: Int? = null,
    val estimatedArrivalAt: Long? = null,
    val rejectionReason: String? = null,
    val branchId: String = Branch.DEFAULT_ID,
    val discountAmount: Double = 0.0,
    val appliedOffer: String? = null,
) {
    val paymentStatusLabel: String
        get() = when (paymentStatus.uppercase()) {
            PAYMENT_UNPAID -> "Unpaid"
            PAYMENT_PENDING -> "Pending"
            PAYMENT_PAID -> "Paid"
            PAYMENT_FAILED -> "Failed"
            else -> paymentStatus.lowercase().replaceFirstChar(Char::uppercase)
        }

    val paymentSummary: String
        get() = "$paymentMethod · $paymentStatusLabel"

    companion object {
        const val PAY_ON_DELIVERY = "Pay on delivery"
        const val PAYMENT_UNPAID = "UNPAID"
        const val PAYMENT_PENDING = "PENDING"
        const val PAYMENT_PAID = "PAID"
        const val PAYMENT_FAILED = "FAILED"
    }
}

sealed interface Session {
    data object Loading : Session

    data object SignedOut : Session

    data class Ready(val user: UserProfile) : Session
}
