package com.example.fursatrestaurants.ui.cart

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
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.CartItem
import com.example.fursatrestaurants.data.repo.CartRepository
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.databinding.FragmentCartBinding
import com.example.fursatrestaurants.databinding.ItemCartBinding
import com.example.fursatrestaurants.ui.common.bindTotals
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.loadFood
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CartFragment : Fragment(R.layout.fragment_cart) {
    private val viewModel: CartViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCartBinding.bind(view)
        val adapter = CartAdapter(
            onIncrease = { item ->
                if (item.quantity < CartRepository.MAX_QUANTITY) {
                    viewModel.setQuantity(item.key, item.quantity + 1)
                }
            },
            onDecrease = { item ->
                if (item.quantity > 1) viewModel.setQuantity(item.key, item.quantity - 1)
            },
            onRemove = { item ->
                confirm(
                    getString(R.string.remove_item_title),
                    getString(R.string.remove_item_message, item.name),
                    getString(R.string.remove),
                ) { viewModel.remove(item.key) }
            },
        )
        binding.cartList.layoutManager = LinearLayoutManager(requireContext())
        binding.cartList.adapter = adapter
        binding.browseButton.setOnClickListener { findNavController().popBackStack(R.id.homeFragment, false) }
        binding.checkoutButton.setOnClickListener { findNavController().navigate(R.id.checkoutFragment) }

        collectStarted {
            viewModel.items.collect { items ->
                val empty = items.isEmpty()
                binding.emptyGroup.isVisible = empty
                binding.cartList.isVisible = !empty
                binding.summaryCard.isVisible = !empty
                binding.checkoutButton.isVisible = !empty
                adapter.submitList(items)
                val subtotal = Pricing.subtotal(items)
                binding.totals.bindTotals(subtotal)
            }
        }
    }
}

class CartViewModel(app: Application) : AndroidViewModel(app) {
    private val cart = (app as FursatApp).container.cart
    val items = cart.items.map { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), cart.currentItems())

    fun setQuantity(key: String, quantity: Int) = cart.setQuantity(key, quantity)

    fun remove(key: String) = cart.remove(key)
}

internal class CartAdapter(
    private val onIncrease: (CartItem) -> Unit,
    private val onDecrease: (CartItem) -> Unit,
    private val onRemove: (CartItem) -> Unit,
) : ListAdapter<CartItem, CartAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(ItemCartBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    internal inner class Holder(private val binding: ItemCartBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: CartItem) {
            binding.itemName.text = item.name
            binding.foodImage.loadFood(item.imageUrl)
            binding.foodImage.contentDescription = binding.root.context.getString(R.string.cd_food_image, item.name)
            val note = if (item.available) listOf(item.priceOptionLabel, item.addonSummary).filter(String::isNotBlank).joinToString(" · ") else binding.root.context.getString(R.string.unavailable)
            binding.itemAddons.isVisible = note.isNotBlank()
            binding.itemAddons.text = note
            binding.itemAddons.setTextColor(
                binding.root.context.getColor(if (item.available) R.color.muted else R.color.danger),
            )
            binding.decreaseButton.isEnabled = item.quantity > 1
            binding.quantityValue.text = item.quantity.toString()
            binding.linePrice.text = money(item.lineTotal)
            binding.increaseButton.setOnClickListener { onIncrease(item) }
            binding.decreaseButton.setOnClickListener { onDecrease(item) }
            binding.removeButton.setOnClickListener { onRemove(item) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<CartItem>() {
            override fun areItemsTheSame(oldItem: CartItem, newItem: CartItem) = oldItem.key == newItem.key
            override fun areContentsTheSame(oldItem: CartItem, newItem: CartItem) = oldItem == newItem
        }
    }
}
