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
import com.example.fursatrestaurants.databinding.ItemFeedbackBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.util.formatWhen
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class AdminFeedbackFragment : Fragment(R.layout.fragment_admin_list) {
    private val viewModel: AdminFeedbackViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        binding.toolbar.back(getString(R.string.manage_feedback))
        binding.emptyText.text = getString(R.string.no_feedback)
        val adapter = FeedbackAdapter()
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        collectStarted {
            viewModel.feedback.collect { items ->
                adapter.submitList(items)
                binding.emptyText.isVisible = items.isEmpty()
            }
        }
    }
}

class AdminFeedbackViewModel(app: Application) : AndroidViewModel(app) {
    val feedback = (app as FursatApp).container.orders.orders
        .map { orders -> orders.filter { it.rating != null } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

private class FeedbackAdapter : ListAdapter<Order, FeedbackAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemFeedbackBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    class Holder(private val binding: ItemFeedbackBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(order: Order) {
            val stars = order.rating ?: 0
            binding.stars.text = "★".repeat(stars) + "☆".repeat(5 - stars)
            binding.comment.text = order.feedback?.ifBlank { null } ?: "No written note"
            binding.meta.text = "${order.id} · ${order.customerName} · ${formatWhen(order.updatedAt)}"
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<Order>() {
            override fun areItemsTheSame(oldItem: Order, newItem: Order) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: Order, newItem: Order) = oldItem == newItem
        }
    }
}
