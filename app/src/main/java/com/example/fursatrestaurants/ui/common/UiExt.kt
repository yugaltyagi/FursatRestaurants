package com.example.fursatrestaurants.ui.common

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.findNavController
import androidx.navigation.fragment.findNavController
import coil.load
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
    subtotalValue.text = money(subtotal)
    taxValue.text = money(Pricing.tax(subtotal))
    deliveryValue.text = money(Pricing.delivery(subtotal))
    totalValue.text = money(Pricing.total(subtotal))
}

fun ImageView.loadFood(url: String) {
    when {
        url.isBlank() -> setImageResource(R.drawable.bg_food_placeholder)
        url.startsWith("/") -> load(File(url)) {
            crossfade(true)
            placeholder(R.drawable.bg_food_placeholder)
            error(R.drawable.bg_food_placeholder)
        }
        else -> load(url) {
            crossfade(true)
            placeholder(R.drawable.bg_food_placeholder)
            error(R.drawable.bg_food_placeholder)
        }
    }
}

fun TextView.bindStatus(status: OrderStatus) {
    text = status.label
    val color = context.getColor(status.colorRes())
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
