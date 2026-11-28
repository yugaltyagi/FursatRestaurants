package com.example.fursatrestaurants.ui.common

import android.content.res.ColorStateList
import android.net.Uri
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.findNavController
import androidx.navigation.fragment.findNavController
import coil.load
import coil.request.CachePolicy
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.ViewTotalsBinding
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.money
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

object Args {
    const val FOOD_ID = "foodId"
    const val ORDER_ID = "orderId"
    const val ROLE = "role"
}

fun Fragment.fursat() = (requireActivity().application as FursatApp).container

fun Fragment.collectStarted(block: suspend CoroutineScope.() -> Unit) {
    viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            kotlinx.coroutines.coroutineScope { block() }
        }
    }
}

fun Fragment.goRoot(@IdRes destination: Int, args: android.os.Bundle? = null) {
    val controller = findNavController()
    val options = NavOptions.Builder()
        .setPopUpTo(controller.graph.id, true)
        .setLaunchSingleTop(true)
        .build()
    controller.navigate(destination, args, options)
}

fun Fragment.openRole(role: UserRole) {
    val destination = when (role) {
        UserRole.CUSTOMER -> R.id.homeFragment
        UserRole.STAFF -> R.id.staffOrdersFragment
        UserRole.ADMIN -> R.id.adminHomeFragment
    }
    goRoot(destination)
}

fun Fragment.confirm(title: String, message: String, positive: String, onYes: () -> Unit) {
    MaterialAlertDialogBuilder(requireContext())
        .setTitle(title)
        .setMessage(message)
        .setNegativeButton(R.string.cancel, null)
        .setPositiveButton(positive) { _, _ -> onYes() }
        .show()
}

fun Fragment.snack(message: String) {
    Snackbar.make(requireView(), message, Snackbar.LENGTH_LONG)
        .setActionTextColor(requireContext().getColor(R.color.orange))
        .show()
}

fun MaterialToolbar.back(title: String) {
    this.title = title
    setNavigationIcon(R.drawable.ic_back)
    setNavigationContentDescription(R.string.cd_back)
    setNavigationOnClickListener { it.findNavController().navigateUp() }
}

fun ViewTotalsBinding.bindTotals(subtotal: Double) {
    val bill = Pricing.breakdown(subtotal)
    subtotalValue.text = money(bill.subtotal)
    discountRow.isVisible = bill.discountAmount > 0.0
    discountLabel.text = bill.discountLabel
    discountValue.text = "−${money(bill.discountAmount)}"
    taxValue.text = money(bill.tax)
    deliveryValue.text = if (bill.freeDelivery) "FREE" else money(bill.deliveryFee)
    deliveryValue.setTextColor(root.context.getColor(if (bill.freeDelivery) R.color.success else R.color.ink))
    totalValue.text = money(bill.total)
}

fun ImageView.loadFood(url: String, targetWidth: Int = 480) {
    when {
        url.isBlank() -> setImageResource(R.drawable.bg_food_placeholder)
        url.startsWith("/") -> load(File(url)) {
            size(targetWidth, targetWidth * 3 / 4)
            crossfade(120)
            memoryCachePolicy(CachePolicy.ENABLED)
            diskCachePolicy(CachePolicy.ENABLED)
            placeholder(R.drawable.bg_food_placeholder)
            error(R.drawable.bg_food_placeholder)
        }
        else -> load(url.optimizedFoodImageUrl(targetWidth)) {
            size(targetWidth, targetWidth * 3 / 4)
            crossfade(120)
            memoryCachePolicy(CachePolicy.ENABLED)
            diskCachePolicy(CachePolicy.ENABLED)
            placeholder(R.drawable.bg_food_placeholder)
            error(R.drawable.bg_food_placeholder)
        }
    }
}

private fun String.optimizedFoodImageUrl(targetWidth: Int): String {
    if (!startsWith("https://images.unsplash.com/")) return this
    return Uri.parse(this).buildUpon().clearQuery()
        .appendQueryParameter("auto", "format")
        .appendQueryParameter("fit", "crop")
        .appendQueryParameter("w", targetWidth.coerceIn(320, 960).toString())
        .appendQueryParameter("q", "65")
        .build().toString()
}

fun TextView.bindStatus(status: OrderStatus) {
    text = status.label
    bindStatusPill(context.getColor(status.colorRes()))
}

fun TextView.bindPaymentStatus(paymentStatus: String) {
    val colorRes = when (paymentStatus.uppercase()) {
        com.example.fursatrestaurants.data.model.Order.PAYMENT_PAID -> R.color.success
        com.example.fursatrestaurants.data.model.Order.PAYMENT_FAILED -> R.color.danger
        com.example.fursatrestaurants.data.model.Order.PAYMENT_PENDING,
        com.example.fursatrestaurants.data.model.Order.PAYMENT_UNPAID -> R.color.orange
        else -> R.color.muted
    }
    bindStatusPill(context.getColor(colorRes))
}

private fun TextView.bindStatusPill(color: Int) {
    setTextColor(color)
    background = GradientDrawable().apply {
        cornerRadius = 20f * resources.displayMetrics.density
        setColor(Color.argb(36, Color.red(color), Color.green(color), Color.blue(color)))
    }
    val horizontal = (10 * resources.displayMetrics.density).toInt()
    val vertical = (4 * resources.displayMetrics.density).toInt()
    setPadding(horizontal, vertical, horizontal, vertical)
    textSize = 12f
}

fun OrderStatus.colorRes(): Int = when (this) {
    OrderStatus.PAYMENT_PENDING -> R.color.orange
    OrderStatus.RECEIVED -> R.color.orange
    OrderStatus.PREPARING -> R.color.star
    OrderStatus.READY -> R.color.teal
    OrderStatus.OUT_FOR_DELIVERY -> R.color.info
    OrderStatus.DELIVERED -> R.color.success
    OrderStatus.REJECTED -> R.color.danger
}

fun Fragment.orderArgs(orderId: String) = bundleOf(Args.ORDER_ID to orderId)

fun View.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun TextView.tint(color: Int) {
    backgroundTintList = ColorStateList.valueOf(color)
}
