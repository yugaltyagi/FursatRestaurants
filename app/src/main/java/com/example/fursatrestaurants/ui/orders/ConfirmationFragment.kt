package com.example.fursatrestaurants.ui.orders

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.databinding.FragmentConfirmationBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.bindStatus
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.goRoot
import com.example.fursatrestaurants.ui.common.orderArgs
import com.example.fursatrestaurants.util.itemSummary
import com.example.fursatrestaurants.util.money
import android.widget.Toast
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn

class ConfirmationFragment : Fragment(R.layout.fragment_confirmation) {
    private val viewModel: OrderDetailViewModel by viewModels {
        OrderDetailViewModel.factory(requireActivity().application, requireArguments().getString(Args.ORDER_ID).orEmpty())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentConfirmationBinding.bind(view)
        binding.trackButton.setOnClickListener {
            val id = viewModel.orderId
            findNavController().navigate(R.id.trackingFragment, orderArgs(id))
        }
        binding.homeButton.setOnClickListener { goRoot(R.id.homeFragment) }
        leaveIfMissing(viewModel)
        collectStarted {
            viewModel.order.collect { order ->
                binding.progress.isVisible = order == null
                binding.orderId.text = order?.id.orEmpty()
                binding.summary.text = order?.itemSummary().orEmpty()
                binding.total.text = order?.let { money(it.total) }.orEmpty()
                if (order != null) binding.status.bindStatus(order.status)
            }
        }
    }
}

class OrderDetailViewModel(app: Application, val orderId: String) : AndroidViewModel(app) {
    private val orders = (app as FursatApp).container.orders
    val order = orders.orders.map { list -> list.find { it.id == orderId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), orders.order(orderId))

    /** True once orders have loaded and this order is not among them. */
    val missing = combine(orders.orders, orders.loading) { list, loading ->
        !loading && list.none { it.id == orderId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    companion object {
        fun factory(app: Application, orderId: String) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return OrderDetailViewModel(app, orderId) as T
            }
        }
    }
}

/** Leaves an order screen with a message when the order id doesn't exist. */
fun Fragment.leaveIfMissing(viewModel: OrderDetailViewModel) {
    collectStarted {
        launch {
            viewModel.missing.first { it }
            Toast.makeText(requireContext(), R.string.order_not_found, Toast.LENGTH_SHORT).show()
            findNavController().navigateUp()
        }
    }
}

fun Order.linesText(): String = items.joinToString("\n") { line ->
    val addons = if (line.addonSummary.isBlank()) "" else " (${line.addonSummary})"
    val size = line.priceOptionLabel.takeIf(String::isNotBlank)?.let { " ($it)" }.orEmpty()
    "${line.quantity} × ${line.name}$size$addons"
}
