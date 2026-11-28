package com.example.fursatrestaurants.util

import com.example.fursatrestaurants.data.model.CartItem
import kotlin.math.round

object Pricing {
    const val TAX_RATE = 0.05
    const val DELIVERY_FEE = 30.0
    const val FREE_DELIVERY_THRESHOLD = 299.0
    const val DISCOUNT_10_THRESHOLD = 399.0
    const val DISCOUNT_20_THRESHOLD = 999.0

    data class Breakdown(
        val subtotal: Double,
        val discountAmount: Double,
        val discountPercent: Int,
        val appliedOffer: String?,
        val discountedSubtotal: Double,
        val tax: Double,
        val deliveryFee: Double,
        val total: Double,
    ) {
        val freeDelivery: Boolean get() = subtotal > FREE_DELIVERY_THRESHOLD
        val discountLabel: String get() = "Flat $discountPercent% off"
    }

    fun subtotal(items: List<CartItem>): Double = round2(items.sumOf { it.lineTotal })

    fun discountPercent(subtotal: Double): Int = when {
        subtotal > DISCOUNT_20_THRESHOLD -> 20
        subtotal > DISCOUNT_10_THRESHOLD -> 10
        else -> 0
    }

    fun discount(subtotal: Double): Double = round2(subtotal * discountPercent(subtotal) / 100.0)

    fun discountedSubtotal(subtotal: Double): Double = round2(subtotal - discount(subtotal))

    fun tax(subtotal: Double): Double = round2(discountedSubtotal(subtotal) * TAX_RATE)

    fun delivery(subtotal: Double): Double = breakdown(subtotal).deliveryFee

    fun breakdown(subtotal: Double): Breakdown {
        val safeSubtotal = round2(subtotal.coerceAtLeast(0.0))
        val percent = discountPercent(safeSubtotal)
        val discount = round2(safeSubtotal * percent / 100.0)
        val discounted = round2(safeSubtotal - discount)
        val delivery = when {
            safeSubtotal <= 0.0 -> 0.0
            safeSubtotal > FREE_DELIVERY_THRESHOLD -> 0.0
            else -> DELIVERY_FEE
        }
        val tax = round2(discounted * TAX_RATE)
        return Breakdown(
            subtotal = safeSubtotal,
            discountAmount = discount,
            discountPercent = percent,
            appliedOffer = when (percent) { 20 -> "FLAT_20"; 10 -> "FLAT_10"; else -> null },
            discountedSubtotal = discounted,
            tax = tax,
            deliveryFee = delivery,
            total = round2(discounted + tax + delivery),
        )
    }

    fun total(subtotal: Double): Double = breakdown(subtotal).total

    fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
