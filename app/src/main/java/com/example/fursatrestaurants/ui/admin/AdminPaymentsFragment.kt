package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.databinding.FragmentAdminListBinding
import com.example.fursatrestaurants.databinding.ItemPaymentBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.bindStatus
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

class AdminPaymentsFragment : Fragment(R.layout.fragment_admin_list) {
    private val viewModel: AdminPaymentsViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        binding.toolbar.back(getString(R.string.manage_payments))
        binding.emptyText.text = getString(R.string.no_payments)
        val adapter = PaymentAdapter()
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        collectStarted {
            viewModel.orders.collect { orders ->
                adapter.submitList(orders)
                binding.emptyText.isVisible = orders.isEmpty()
            }
        }
    }
}

class AdminPaymentsViewModel(app: Application) : AndroidViewModel(app) {
    val orders = (app as FursatApp).container.orders.orders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

private class PaymentAdapter : ListAdapter<Order, PaymentAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPaymentBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    class Holder(private val binding: ItemPaymentBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(order: Order) {
            binding.orderId.text = order.id
            binding.customer.text = "${order.customerName} · ${order.phone}"
            binding.amount.text = money(order.total)
            binding.method.bindStatus(order.status)
            binding.method.text = "${order.paymentMethod} · ${order.status.label}"
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<Order>() {
            override fun areItemsTheSame(oldItem: Order, newItem: Order) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: Order, newItem: Order) = oldItem == newItem
        }
    }
}
