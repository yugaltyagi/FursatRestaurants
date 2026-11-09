package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.databinding.FragmentAdminFoodEditBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.loadFood
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Validators
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class AdminFoodEditFragment : Fragment(R.layout.fragment_admin_food_edit) {
    private val foodId: String by lazy { requireArguments().getString(Args.FOOD_ID).orEmpty() }
    private val viewModel: AdminFoodEditViewModel by viewModels {
        AdminFoodEditViewModel.factory(requireActivity().application, foodId)
    }
    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.stageImage(uri)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminFoodEditBinding.bind(view)
        val editing = foodId.isNotBlank()
        binding.toolbar.back(getString(if (editing) R.string.edit_food else R.string.add_food))
        binding.deleteButton.isVisible = editing
        binding.photoButton.setOnClickListener { picker.launch("image/*") }
        val existing = viewModel.existing
        if (existing != null && binding.nameInput.text.isNullOrBlank()) {
            binding.nameInput.setText(existing.name)
            binding.descriptionInput.setText(existing.description)
            val price = existing.price
            binding.priceInput.setText(if (price % 1.0 == 0.0) price.toLong().toString() else price.toString())
            binding.imageInput.setText(existing.imageUrl)
            binding.availableSwitch.isChecked = existing.isAvailable
        }
        binding.saveButton.setOnClickListener { save(binding) }
        binding.deleteButton.setOnClickListener {
            val name = binding.nameInput.text?.toString().orEmpty().ifBlank { "This dish" }
            confirm(getString(R.string.delete_food_title), getString(R.string.delete_food_message, name), getString(R.string.delete)) {
                viewModel.delete()
            }
        }
        collectStarted {
            launch {
                viewModel.categories.collect { categories ->
                    val names = categories.map { it.name }
                    binding.categoryInput.setAdapter(
                        ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, names),
                    )
                    if (binding.categoryInput.text.isNullOrBlank()) {
                        val selected = categories.find { it.id == existing?.categoryId }?.name ?: names.firstOrNull().orEmpty()
                        binding.categoryInput.setText(selected, false)
                    }
                }
            }
            launch {
                viewModel.preview.collect { url ->
                    if (url.isNotBlank()) binding.preview.loadFood(url)
                }
            }
            launch {
                viewModel.events.collect { event ->
                    binding.saveButton.isEnabled = true
                    when (event) {
                        EditEvent.Done -> findNavController().navigateUp()
                        is EditEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }

    private fun save(binding: FragmentAdminFoodEditBinding) {
        val name = binding.nameInput.text?.toString().orEmpty()
        val description = binding.descriptionInput.text?.toString().orEmpty()
        val price = binding.priceInput.text?.toString()?.toDoubleOrNull()
        val categoryName = binding.categoryInput.text?.toString().orEmpty()
        binding.nameLayout.error = if (Validators.isName(name)) null else getString(R.string.error_name)
        binding.descriptionLayout.error = if (description.trim().length >= 4) null else getString(R.string.error_required)
        binding.priceLayout.error = if (price != null && price > 0) null else getString(R.string.error_price)
        binding.categoryLayout.error = if (categoryName.isBlank()) getString(R.string.error_required) else null
        if (listOf(binding.nameLayout, binding.descriptionLayout, binding.priceLayout, binding.categoryLayout).any { it.error != null }) return
        binding.saveButton.isEnabled = false
        viewModel.save(
            name = name,
            description = description,
            price = price ?: 0.0,
            categoryName = categoryName,
            imageUrl = binding.imageInput.text?.toString().orEmpty(),
            available = binding.availableSwitch.isChecked,
        )
    }
}

sealed interface EditEvent {
    data object Done : EditEvent
    data class Message(val text: String) : EditEvent
}

class AdminFoodEditViewModel(app: Application, private val foodId: String) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    val existing = container.menu.food(foodId)
    val categories = container.menu.categories
    private var pendingUri: Uri? = null
    private val _preview = MutableStateFlow(existing?.imageUrl.orEmpty())
    val preview = _preview.asStateFlow()
    private val _events = MutableSharedFlow<EditEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun stageImage(uri: Uri) {
        pendingUri = uri
        _preview.value = uri.toString()
    }

    fun save(name: String, description: String, price: Double, categoryName: String, imageUrl: String, available: Boolean) {
        viewModelScope.launch {
            val category = categories.value.find { it.name.equals(categoryName, true) }
            if (category == null) {
                _events.emit(EditEvent.Message("Choose a category"))
                return@launch
            }
            val stored = pendingUri?.let { uri ->
                runCatching { container.images.store(uri) }.getOrElse {
                    _events.emit(EditEvent.Message(it.message ?: "Could not save that photo"))
                    return@launch
                }
            }
            val current = container.menu.food(foodId)
            val food = FoodItem(
                id = current?.id ?: "food_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                description = description.trim(),
                price = price,
                rating = current?.rating ?: 0.0,
                ratingCount = current?.ratingCount ?: 0,
                categoryId = category.id,
                imageUrl = stored ?: imageUrl.trim().ifBlank { current?.imageUrl.orEmpty() },
                addons = current?.addons.orEmpty(),
                isAvailable = available,
            )
            val result = container.menu.saveFood(food)
            result.onSuccess { _events.emit(EditEvent.Done) }
                .onFailure { _events.emit(EditEvent.Message(it.message ?: "Could not save the dish")) }
        }
    }

    fun delete() {
        viewModelScope.launch {
            val result = container.menu.deleteFood(foodId)
            result.onSuccess { _events.emit(EditEvent.Done) }
                .onFailure { _events.emit(EditEvent.Message(it.message ?: "Could not delete the dish")) }
        }
    }

    companion object {
        fun factory(app: Application, foodId: String) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return AdminFoodEditViewModel(app, foodId) as T
            }
        }
    }
}
