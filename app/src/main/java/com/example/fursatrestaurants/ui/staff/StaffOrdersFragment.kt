package com.example.fursatrestaurants.ui.staff

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.databinding.FragmentStaffOrdersBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.fursat
import com.example.fursatrestaurants.ui.common.goRoot
import com.example.fursatrestaurants.ui.common.orderArgs
import com.example.fursatrestaurants.ui.orders.OrderAdapter
import com.example.fursatrestaurants.ui.orders.OrderListItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class StaffOrdersFragment : Fragment(R.layout.fragment_staff_orders) {
    private val viewModel: StaffOrdersViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentStaffOrdersBinding.bind(view)
        binding.inventoryButton.setOnClickListener { findNavController().navigate(R.id.inventoryFragment) }
        if (!viewModel.hasBranch) binding.emptyText.text = "Ask an admin to assign your account to a branch to see its orders."
        binding.toolbar.setOnMenuItemClickListener {
            if (it.itemId == R.id.action_logout) {
                confirm(getString(R.string.logout_title), getString(R.string.logout_message), getString(R.string.logout)) {
                    fursat().auth.logout()
                    goRoot(R.id.otpFragment)
                }
                true
            } else {
                false
            }
        }
        val adapter = OrderAdapter(getString(R.string.view_order)) { order ->
            findNavController().navigate(R.id.staffDetailFragment, orderArgs(order.id))
        }
        binding.orderList.layoutManager = LinearLayoutManager(requireContext())
        binding.orderList.adapter = adapter
        collectStarted {
            viewModel.rows.collect { rows ->
                adapter.submitList(rows)
                binding.emptyText.isVisible = rows.isEmpty()
            }
        }
    }
}

class StaffOrdersViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    private val orders = container.orders.orders
    private val branchId = container.auth.current()?.branchId
    val hasBranch: Boolean get() = branchId != null
    val rows = orders.map { list ->
        val branchOrders = list.filter { it.branchId == branchId }
        val queue = branchOrders.filter {
            val paymentReady = it.paymentMethod == com.example.fursatrestaurants.data.model.Order.PAY_ON_DELIVERY ||
                it.paymentStatus == com.example.fursatrestaurants.data.model.Order.PAYMENT_PAID
            paymentReady && it.status != OrderStatus.PAYMENT_PENDING && !it.status.isTerminal
        }
        val done = branchOrders.filter { it.status == OrderStatus.DELIVERED }
        val rejected = branchOrders.filter { it.status == OrderStatus.REJECTED }
        buildList {
            if (queue.isNotEmpty()) {
                add(OrderListItem.Header("Kitchen queue"))
                queue.forEach { add(OrderListItem.Row(it)) }
            }
            if (done.isNotEmpty()) {
                add(OrderListItem.Header("Completed"))
                done.forEach { add(OrderListItem.Row(it)) }
            }
            if (rejected.isNotEmpty()) {
                add(OrderListItem.Header("Rejected"))
                rejected.forEach { add(OrderListItem.Row(it)) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
