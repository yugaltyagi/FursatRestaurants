package com.example.fursatrestaurants.ui.orders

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
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentOrdersBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.orderArgs
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OrdersFragment : Fragment(R.layout.fragment_orders) {
    private val viewModel: OrdersViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentOrdersBinding.bind(view)
        val adapter = OrderAdapter(getString(R.string.view_order)) { order ->
            findNavController().navigate(R.id.trackingFragment, orderArgs(order.id))
        }
        binding.orderList.layoutManager = LinearLayoutManager(requireContext())
        binding.orderList.adapter = adapter
        collectStarted {
            launch {
                viewModel.rows.collect { rows ->
                    adapter.submitList(rows)
                    binding.emptyGroup.isVisible = rows.isEmpty() && !viewModel.loading.value
                    binding.orderList.isVisible = rows.isNotEmpty()
                }
            }
            launch {
                viewModel.loading.collect { loading ->
                    binding.progress.isVisible = loading && adapter.currentList.isEmpty()
                }
            }
        }
    }
}

class OrdersViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    val loading = container.orders.loading
    val rows = combine(container.orders.orders, container.auth.session) { orders, session ->
        val userId = (session as? Session.Ready)?.user?.id ?: return@combine emptyList()
        val mine = orders.filter { it.userId == userId }
        val current = mine.filter { it.status != OrderStatus.DELIVERED }
        val previous = mine.filter { it.status == OrderStatus.DELIVERED }
        buildList {
            if (current.isNotEmpty()) {
                add(OrderListItem.Header("Current"))
                current.forEach { add(OrderListItem.Row(it)) }
            }
            if (previous.isNotEmpty()) {
                add(OrderListItem.Header("Previous orders"))
                previous.forEach { add(OrderListItem.Row(it)) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
