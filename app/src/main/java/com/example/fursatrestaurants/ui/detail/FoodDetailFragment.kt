package com.example.fursatrestaurants.ui.detail

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Addon
import com.example.fursatrestaurants.data.model.PriceOption
import com.example.fursatrestaurants.data.repo.CartRepository
import com.example.fursatrestaurants.databinding.FragmentFoodDetailBinding
import com.example.fursatrestaurants.databinding.ItemAddonBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.loadFood
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.money
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FoodDetailFragment : Fragment(R.layout.fragment_food_detail) {
    private val viewModel: FoodDetailViewModel by viewModels {
        FoodDetailViewModel.factory(
            requireActivity().application,
            requireArguments().getString(Args.FOOD_ID).orEmpty(),
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentFoodDetailBinding.bind(view)
        val addons = AddonAdapter { id, checked -> viewModel.toggle(id, checked) }
        binding.addonList.layoutManager = LinearLayoutManager(requireContext())
        binding.addonList.adapter = addons
        binding.backButton.setOnClickListener { findNavController().navigateUp() }
        binding.decreaseButton.setOnClickListener { viewModel.decrease() }
        binding.increaseButton.setOnClickListener { viewModel.increase() }
        binding.addToCartButton.setOnClickListener {
            val added = viewModel.addToCart()
            if (!added) Snackbar.make(binding.root, R.string.unavailable, Snackbar.LENGTH_LONG)
                .setAnchorView(binding.bottomBar)
                .show()
        }
        val optionButtons = mutableMapOf<Int, String>()
        binding.priceOptionGroup.addOnButtonCheckedListener { group, checkedId, isChecked ->
            if (isChecked) viewModel.selectPriceOption(optionButtons[checkedId])
        }

        collectStarted {
            launch {
                viewModel.ui.collect { ui ->
                    val food = ui.food
                    binding.missingText.isVisible = food == null
                    binding.scroll.isVisible = food != null
                    binding.bottomBar.isVisible = food != null
                    binding.backButton.isVisible = true
                    if (food == null) return@collect
                    binding.foodName.text = food.name
                    binding.foodDescription.text = food.description
                    binding.foodRating.text = "${food.rating} ★  (${food.ratingCount})"
                    binding.foodPrice.text = if (food.priceOptions.size > 1) "From ${money(food.priceOptions.minOf { it.price })}" else money(food.priceOptions.singleOrNull()?.price ?: food.price)
                    if (binding.priceOptionGroup.childCount != food.priceOptions.size) {
                        binding.priceOptionGroup.removeAllViews()
                        optionButtons.clear()
                        food.priceOptions.forEachIndexed { index, option ->
                            val button = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                                id = View.generateViewId()
                                text = "${option.label}  ·  ${money(option.price)}"
                                isCheckable = true
                                layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                    marginEnd = if (index < food.priceOptions.lastIndex) 8 else 0
                                }
                            }
                            optionButtons[button.id] = option.id
                            binding.priceOptionGroup.addView(button)
                        }
                    }
                    binding.priceOptionGroup.isVisible = food.priceOptions.size > 1
                    ui.priceOption?.let { selected ->
                        food.priceOptions.firstOrNull { it.id == selected.id }?.let { current ->
                            val index = food.priceOptions.indexOf(current)
                            binding.priceOptionGroup.check(binding.priceOptionGroup.getChildAt(index).id)
                        }
                    }
                    binding.heroImage.loadFood(food.imageUrl, targetWidth = 960)
                    binding.heroImage.contentDescription = getString(R.string.cd_food_image, food.name)
                    binding.quantityValue.text = ui.quantity.toString()
                    binding.decreaseButton.isEnabled = ui.quantity > 1
                    binding.increaseButton.isEnabled = ui.quantity < CartRepository.MAX_QUANTITY
                    binding.linePrice.text = money(ui.linePrice)
                    binding.addToCartButton.isEnabled = food.isAvailable
                    binding.addToCartButton.text = getString(if (food.isAvailable) R.string.add_to_cart else R.string.unavailable)
                    binding.customizeTitle.isVisible = food.addons.isNotEmpty()
                    binding.addonList.isVisible = food.addons.isNotEmpty()
                    addons.submitList(food.addons.map { AddonRow(it, it.id in ui.selectedIds) })
                }
            }
        }
    }
}

data class AddonRow(val addon: Addon, val checked: Boolean)

class FoodDetailViewModel(app: Application, private val foodId: String) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    private val quantity = MutableStateFlow(1)
    private val selected = MutableStateFlow<Set<String>>(emptySet())
    private val selectedOptionId = MutableStateFlow<String?>(null)
    private val food = container.menu.foods.combine(MutableStateFlow(foodId)) { foods, id ->
        foods.find { it.id == id }
    }
    val ui = combine(food, quantity, selected, selectedOptionId) { item, qty, ids, optionId ->
        val option = item?.priceOptions?.firstOrNull { it.id == optionId }
            ?: item?.priceOptions?.singleOrNull()
            ?: item?.priceOptions?.firstOrNull()
        val extra = item?.addons?.filter { it.id in ids }?.sumOf { it.price } ?: 0.0
        val price = if (item == null) 0.0 else Pricing.round2(((option?.price ?: item.price) + extra) * qty)
        DetailUi(item, qty, ids, price, option)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUi(null, 1, emptySet(), 0.0))

    fun increase() {
        if (quantity.value < CartRepository.MAX_QUANTITY) quantity.value += 1
    }

    fun decrease() {
        if (quantity.value > 1) quantity.value -= 1
    }

    fun toggle(id: String, checked: Boolean) {
        selected.value = if (checked) selected.value + id else selected.value - id
    }

    fun selectPriceOption(id: String?) { selectedOptionId.value = id }

    fun addToCart(): Boolean {
        val state = ui.value
        val item = state.food ?: return false
        val addons = item.addons.filter { it.id in state.selectedIds }
        return container.cart.add(item, state.quantity, addons, state.priceOption?.id)
    }

    companion object {
        fun factory(app: Application, foodId: String) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return FoodDetailViewModel(app, foodId) as T
            }
        }
    }
}

data class DetailUi(
    val food: com.example.fursatrestaurants.data.model.FoodItem?,
    val quantity: Int,
    val selectedIds: Set<String>,
    val linePrice: Double,
    val priceOption: PriceOption? = null,
)

private class AddonAdapter(
    private val onToggle: (String, Boolean) -> Unit,
) : ListAdapter<AddonRow, AddonAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(ItemAddonBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemAddonBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: AddonRow) {
            binding.addonCheck.setOnCheckedChangeListener(null)
            binding.addonCheck.text = row.addon.name
            binding.addonCheck.isChecked = row.checked
            binding.addonPrice.text = binding.root.context.getString(R.string.addon_price, money(row.addon.price))
            binding.addonCheck.setOnCheckedChangeListener { _, checked -> onToggle(row.addon.id, checked) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<AddonRow>() {
            override fun areItemsTheSame(oldItem: AddonRow, newItem: AddonRow) = oldItem.addon.id == newItem.addon.id
            override fun areContentsTheSame(oldItem: AddonRow, newItem: AddonRow) = oldItem == newItem
        }
    }
}
