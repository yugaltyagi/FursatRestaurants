package com.example.fursatrestaurants.util

import com.example.fursatrestaurants.data.model.CartItem
import kotlin.math.round

object Pricing {
    const val TAX_RATE = 0.05
    const val DELIVERY_FEE = 30.0

    fun subtotal(items: List<CartItem>): Double = round2(items.sumOf { it.lineTotal })

    fun tax(subtotal: Double): Double = round2(subtotal * TAX_RATE)

    fun delivery(subtotal: Double): Double = if (subtotal <= 0.0) 0.0 else DELIVERY_FEE

    fun total(subtotal: Double): Double = round2(subtotal + tax(subtotal) + delivery(subtotal))

    fun round2(value: Double): Double = round(value * 100.0) / 100.0
}
