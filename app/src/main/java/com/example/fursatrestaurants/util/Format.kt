package com.example.fursatrestaurants.util

import com.example.fursatrestaurants.data.model.Order
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun money(amount: Double): String {
    val rounded = Pricing.round2(amount)
    return if (rounded % 1.0 == 0.0) {
        "₹${rounded.toLong()}"
    } else {
        "₹${String.format(Locale.US, "%.2f", rounded)}"
    }
}

fun formatWhen(millis: Long): String =
    SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(Date(millis))

fun Order.itemSummary(): String {
    if (items.isEmpty()) return ""
    val shown = items.take(3).joinToString { line ->
        val size = line.priceOptionLabel.takeIf(String::isNotBlank)?.let { " ($it)" }.orEmpty()
        "${line.quantity} × ${line.name}$size"
    }
    val extra = items.size - 3
    return if (extra > 0) "$shown +$extra more" else shown
}

fun newOrderId(existing: Set<String>): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    repeat(8) {
        val id = "FR" + buildString { repeat(6) { append(alphabet.random()) } }
        if (id !in existing) return id
    }
    return "FR" + System.currentTimeMillis().toString().takeLast(8)
}
