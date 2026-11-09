package com.example.fursatrestaurants.ui.home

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
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentHomeBinding
import com.example.fursatrestaurants.databinding.ItemCategoryBinding
import com.example.fursatrestaurants.databinding.ItemFoodBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.loadFood
import com.example.fursatrestaurants.util.money
import com.google.android.material.snackbar.Snackbar
import androidx.core.widget.doAfterTextChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeFragment : Fragment(R.layout.fragment_home) {
    private val viewModel: HomeViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentHomeBinding.bind(view)
        var scrollToTop = false
        val categories = CategoryAdapter {
            scrollToTop = true
            viewModel.select(it)
        }
        val foods = FoodAdapter(
            onOpen = { food ->
                findNavController().navigate(R.id.foodDetailFragment, bundleOf(Args.FOOD_ID to food.id))
            },
            onAdd = { food ->
                val added = viewModel.add(food)
                val text = if (added) getString(R.string.added_to_cart) else getString(R.string.unavailable)
                val bar = Snackbar.make(binding.root, text, Snackbar.LENGTH_SHORT)
                if (added) bar.setAction(R.string.view_cart) { findNavController().navigate(R.id.cartFragment) }
                bar.show()
            },
        )
        binding.searchInput.doAfterTextChanged {
            scrollToTop = true
            viewModel.search(it?.toString().orEmpty())
        }
        binding.categoryList.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.categoryList.adapter = categories
        binding.foodList.layoutManager = LinearLayoutManager(requireContext())
        binding.foodList.adapter = foods

        collectStarted {
            launch { viewModel.greeting.collect { binding.greeting.text = getString(R.string.hello_name, it) } }
            launch { viewModel.chips.collect { categories.submitList(it) } }
            launch {
                viewModel.foods.collect { list ->
                    foods.submitList(list) {
                        if (scrollToTop) binding.foodList.scrollToPosition(0)
                        scrollToTop = false
                    }
                }
            }
            launch { viewModel.loading.collect { binding.progress.isVisible = it } }
            launch {
                viewModel.message.collect { message ->
                    binding.menuMessage.isVisible = !message.isNullOrBlank()
                    binding.menuMessage.text = message
                }
            }
            launch {
                combine(viewModel.foods, viewModel.loading, viewModel.query) { items, loading, query ->
                    when {
                        items.isNotEmpty() || loading -> null
                        query.isNotBlank() -> getString(R.string.no_search_results)
                        else -> getString(R.string.menu_empty)
                    }
                }.collect { empty ->
                    binding.emptyText.isVisible = empty != null
                    if (empty != null) binding.emptyText.text = empty
                }
            }
        }
    }
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    private val selected = MutableStateFlow(ALL)
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    val loading = container.menu.loading
    val message = container.menu.message
    val foods = combine(container.menu.foods, selected, _query) { foods, category, query ->
        val term = query.trim()
        foods.filter { food ->
            food.isAvailable &&
                (category == ALL || food.categoryId == category) &&
                (term.isEmpty() || food.name.contains(term, true) || food.description.contains(term, true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val chips = combine(container.menu.categories, selected) { categories, current ->
        listOf(CategoryChip(ALL, "All", current == ALL)) + categories.map {
            CategoryChip(it.id, it.name, it.id == current)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val greeting = container.auth.session.map { session ->
        val name = (session as? Session.Ready)?.user?.name?.substringBefore(" ").orEmpty()
        name.ifBlank { "there" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "there")

    fun select(id: String) {
        selected.value = id
    }

    fun search(text: String) {
        _query.value = text
    }

    fun add(food: FoodItem): Boolean = container.cart.add(food, 1, emptyList())

    companion object {
        const val ALL = "all"
    }
}

data class CategoryChip(val id: String, val name: String, val selected: Boolean)

private class CategoryAdapter(
    private val onClick: (String) -> Unit,
) : ListAdapter<CategoryChip, CategoryAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(ItemCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemCategoryBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(chip: CategoryChip) {
            binding.categoryName.text = chip.name
            binding.categoryName.isSelected = chip.selected
            binding.categoryName.setOnClickListener { onClick(chip.id) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<CategoryChip>() {
            override fun areItemsTheSame(oldItem: CategoryChip, newItem: CategoryChip) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: CategoryChip, newItem: CategoryChip) = oldItem == newItem
        }
    }
}

private class FoodAdapter(
    private val onOpen: (FoodItem) -> Unit,
    private val onAdd: (FoodItem) -> Unit,
) : ListAdapter<FoodItem, FoodAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(ItemFoodBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemFoodBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(food: FoodItem) {
            binding.foodName.text = food.name
            binding.foodDescription.text = food.description
            binding.foodRating.text = "${food.rating} ★"
            binding.foodPrice.text = money(food.price)
            binding.foodImage.loadFood(food.imageUrl)
            binding.foodImage.contentDescription = binding.root.context.getString(R.string.cd_food_image, food.name)
            binding.root.setOnClickListener { onOpen(food) }
            binding.addButton.setOnClickListener { onAdd(food) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<FoodItem>() {
            override fun areItemsTheSame(oldItem: FoodItem, newItem: FoodItem) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: FoodItem, newItem: FoodItem) = oldItem == newItem
        }
    }
}
