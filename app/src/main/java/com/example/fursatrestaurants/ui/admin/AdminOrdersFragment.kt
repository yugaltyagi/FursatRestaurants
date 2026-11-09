package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.databinding.FragmentAdminListBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.ui.orders.OrderAdapter
import com.example.fursatrestaurants.ui.orders.OrderListItem
import com.example.fursatrestaurants.util.itemSummary
import com.example.fursatrestaurants.util.money
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminOrdersFragment : Fragment(R.layout.fragment_admin_list) {
    private val viewModel: AdminOrdersViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        binding.toolbar.back(getString(R.string.manage_orders))
        binding.emptyText.text = getString(R.string.no_orders)
        val adapter = OrderAdapter(getString(R.string.change_status)) { showStatusDialog(it) }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        collectStarted {
            launch {
                viewModel.rows.collect { rows ->
                    adapter.submitList(rows)
                    binding.emptyText.isVisible = rows.isEmpty()
                }
            }
            launch { viewModel.messages.collect { snack(it) } }
        }
    }

    private fun showStatusDialog(order: Order) {
        val statuses = OrderStatus.entries.toTypedArray()
        val labels = statuses.map { it.label }.toTypedArray()
        var picked = order.status.ordinal
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(order.id)
            .setMessage("${order.customerName}\n${order.phone}\n${order.address}\n\n${order.itemSummary()}\n${money(order.total)}")
            .setSingleChoiceItems(labels, picked) { _, which -> picked = which }
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ -> viewModel.update(order.id, statuses[picked]) }
            .show()
    }
}

class AdminOrdersViewModel(app: Application) : AndroidViewModel(app) {
    private val orders = (app as FursatApp).container.orders
    val rows = orders.orders.map { list -> list.map { OrderListItem.Row(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun update(orderId: String, status: OrderStatus) {
        viewModelScope.launch {
            orders.updateStatus(orderId, status)
                .onSuccess { _messages.emit("Status updated") }
                .onFailure { _messages.emit(it.message ?: "Could not update the status") }
        }
    }
}
