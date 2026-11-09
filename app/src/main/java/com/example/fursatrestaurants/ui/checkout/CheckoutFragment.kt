package com.example.fursatrestaurants.ui.checkout

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentCheckoutBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.bindTotals
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.orderArgs
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.Validators
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CheckoutFragment : Fragment(R.layout.fragment_checkout) {
    private val viewModel: CheckoutViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCheckoutBinding.bind(view)
        binding.toolbar.back(getString(R.string.checkout))
        val user = viewModel.user
        if (binding.nameInput.text.isNullOrBlank()) binding.nameInput.setText(user?.name.orEmpty())
        if (binding.phoneInput.text.isNullOrBlank()) binding.phoneInput.setText(user?.phone.orEmpty())
        if (binding.addressInput.text.isNullOrBlank()) binding.addressInput.setText(user?.address.orEmpty())

        binding.placeOrderButton.setOnClickListener {
            val name = binding.nameInput.text?.toString().orEmpty()
            val phone = binding.phoneInput.text?.toString().orEmpty()
            val address = binding.addressInput.text?.toString().orEmpty()
            binding.nameLayout.error = if (Validators.isName(name)) null else getString(R.string.error_name)
            binding.phoneLayout.error = if (Validators.isPhone(phone)) null else getString(R.string.error_phone)
            binding.addressLayout.error = if (Validators.isAddress(address)) null else getString(R.string.error_address)
            if (binding.nameLayout.error != null || binding.phoneLayout.error != null || binding.addressLayout.error != null) return@setOnClickListener
            binding.placeOrderButton.isEnabled = false
            viewModel.place(name, phone, address)
        }

        collectStarted {
            launch {
                viewModel.summary.collect { summary ->
                    binding.summaryText.text = summary.lines.ifBlank { getString(R.string.cart_empty) }
                    binding.totals.bindTotals(summary.subtotal)
                    binding.placeOrderButton.text = getString(R.string.place_order) + " · " + money(Pricing.total(summary.subtotal))
                    if (summary.subtotal <= 0.0) binding.placeOrderButton.isEnabled = false
                }
            }
            launch {
                viewModel.events.collect { event ->
                    binding.placeOrderButton.isEnabled = true
                    when (event) {
                        is CheckoutEvent.Placed -> {
                            val options = NavOptions.Builder()
                                .setPopUpTo(R.id.homeFragment, false)
                                .build()
                            findNavController().navigate(R.id.confirmationFragment, orderArgs(event.orderId), options)
                        }
                        is CheckoutEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }
}

data class CheckoutSummary(val lines: String, val subtotal: Double)

sealed interface CheckoutEvent {
    data class Placed(val orderId: String) : CheckoutEvent
    data class Message(val text: String) : CheckoutEvent
}

class CheckoutViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    val user = (container.auth.session.value as? Session.Ready)?.user
    val summary = container.cart.items.map { items -> items.toSummary() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.cart.currentItems().toSummary())
    private val _events = MutableSharedFlow<CheckoutEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()
    private var placing = false

    fun place(name: String, phone: String, address: String) {
        if (placing) return
        placing = true
        viewModelScope.launch {
            val result = container.orders.place(name, phone, address)
            placing = false
            result.onSuccess { _events.emit(CheckoutEvent.Placed(it.id)) }
                .onFailure { _events.emit(CheckoutEvent.Message(it.message ?: "Could not place the order")) }
        }
    }
}

private fun List<com.example.fursatrestaurants.data.model.CartItem>.toSummary(): CheckoutSummary {
    val lines = joinToString("\n") { item ->
        val addons = if (item.addonSummary.isBlank()) "" else " (${item.addonSummary})"
        "${item.quantity} × ${item.name}$addons"
    }
    return CheckoutSummary(lines, Pricing.subtotal(this))
}
