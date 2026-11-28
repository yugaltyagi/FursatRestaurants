package com.example.fursatrestaurants.ui.orders

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.core.view.isVisible
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.databinding.ItemHeaderBinding
import com.example.fursatrestaurants.databinding.ItemOrderBinding
import com.example.fursatrestaurants.ui.common.bindStatus
import com.example.fursatrestaurants.util.formatWhen
import com.example.fursatrestaurants.util.itemSummary
import com.example.fursatrestaurants.util.money

sealed interface OrderListItem {
    data class Header(val title: String) : OrderListItem
    data class Row(val order: Order) : OrderListItem
}

class OrderAdapter(
    private val actionLabel: String?,
    private val onClick: (Order) -> Unit,
) : ListAdapter<OrderListItem, RecyclerView.ViewHolder>(DIFF) {

    override fun getItemViewType(position: Int): Int =
        if (getItem(position) is OrderListItem.Header) VIEW_HEADER else VIEW_ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_HEADER) {
            HeaderHolder(ItemHeaderBinding.inflate(inflater, parent, false))
        } else {
            RowHolder(ItemOrderBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is OrderListItem.Header -> (holder as HeaderHolder).binding.headerTitle.text = item.title
            is OrderListItem.Row -> (holder as RowHolder).bind(item.order)
        }
    }

    private inner class HeaderHolder(val binding: ItemHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    private inner class RowHolder(private val binding: ItemOrderBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(order: Order) {
            binding.orderId.text = order.id
            binding.orderDate.text = formatWhen(order.createdAt)
            binding.items.text = order.itemSummary()
            binding.payment.text = order.paymentSummary
            binding.amount.text = money(order.total)
            binding.status.bindStatus(order.status)
            binding.actionButton.isVisible = actionLabel != null
            if (actionLabel != null) {
                binding.actionButton.text = actionLabel
                binding.actionButton.setOnClickListener { onClick(order) }
                binding.root.setOnClickListener { onClick(order) }
            } else {
                binding.actionButton.setOnClickListener(null)
                binding.root.setOnClickListener(null)
            }
        }
    }

    private companion object {
        const val VIEW_HEADER = 0
        const val VIEW_ROW = 1
        val DIFF = object : DiffUtil.ItemCallback<OrderListItem>() {
            override fun areItemsTheSame(oldItem: OrderListItem, newItem: OrderListItem): Boolean = when {
                oldItem is OrderListItem.Header && newItem is OrderListItem.Header -> oldItem.title == newItem.title
                oldItem is OrderListItem.Row && newItem is OrderListItem.Row -> oldItem.order.id == newItem.order.id
                else -> false
            }

            override fun areContentsTheSame(oldItem: OrderListItem, newItem: OrderListItem): Boolean = oldItem == newItem
        }
    }
}
