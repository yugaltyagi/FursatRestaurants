package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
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
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.databinding.FragmentAdminListBinding
import com.example.fursatrestaurants.databinding.ItemAdminFoodBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.loadFood
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class AdminFoodFragment : Fragment(R.layout.fragment_admin_list) {
    private val viewModel: AdminFoodViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        binding.toolbar.back(getString(R.string.manage_food))
        binding.primaryButton.isVisible = true
        binding.primaryButton.text = getString(R.string.add_food)
        binding.secondaryButton.isVisible = true
        binding.secondaryButton.text = "Add food photos"
        binding.emptyText.text = getString(R.string.menu_empty)
        val adapter = AdminFoodAdapter { food ->
            findNavController().navigate(R.id.adminFoodEditFragment, bundleOf(Args.FOOD_ID to food.id))
        }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        binding.primaryButton.setOnClickListener {
            findNavController().navigate(R.id.adminFoodEditFragment, bundleOf(Args.FOOD_ID to ""))
        }
        binding.secondaryButton.setOnClickListener {
            confirm("Add food photos", "This adds optimized food photos to the current outlet menu. Prices and availability will not change.", "Add photos") {
                viewModel.addOutletMenuPhotos()
            }
        }
        collectStarted {
            launch {
                viewModel.foods.collect { foods ->
                    adapter.submitList(foods)
                    binding.emptyText.isVisible = foods.isEmpty()
                }
            }
            launch { viewModel.messages.collect { snack(it) } }
        }
    }
}

class AdminFoodViewModel(app: Application) : AndroidViewModel(app) {
    private val menu = (app as FursatApp).container.menu
    val foods = menu.foods
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun addOutletMenuPhotos() {
        viewModelScope.launch {
            val result = menu.addOutletMenuPhotos()
            result.onSuccess { count -> _messages.emit("Added optimized photos to $count dishes.") }
                .onFailure { _messages.emit(it.message ?: "Could not add menu photos") }
        }
    }
}

private class AdminFoodAdapter(
    private val onClick: (FoodItem) -> Unit,
) : ListAdapter<FoodItem, AdminFoodAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemAdminFoodBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemAdminFoodBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(food: FoodItem) {
            binding.foodName.text = food.name
            val hidden = if (food.isAvailable) "" else " · Hidden"
            binding.foodMeta.text = money(food.price) + hidden
            binding.foodImage.loadFood(food.imageUrl)
            binding.root.setOnClickListener { onClick(food) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<FoodItem>() {
            override fun areItemsTheSame(oldItem: FoodItem, newItem: FoodItem) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: FoodItem, newItem: FoodItem) = oldItem == newItem
        }
    }
}
