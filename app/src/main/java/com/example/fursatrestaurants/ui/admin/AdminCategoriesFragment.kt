package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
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
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.databinding.FragmentAdminCategoriesBinding
import com.example.fursatrestaurants.databinding.ItemManageCategoryBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.snack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.UUID

class AdminCategoriesFragment : Fragment(R.layout.fragment_admin_categories) {
    private val viewModel: AdminCategoriesViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminCategoriesBinding.bind(view)
        binding.toolbar.back(getString(R.string.manage_categories))
        val adapter = CategoryManageAdapter(
            onRename = { rename(it) },
            onDelete = { category ->
                confirm(
                    getString(R.string.delete_category_title),
                    getString(R.string.delete_category_message, category.name),
                    getString(R.string.delete),
                ) { viewModel.delete(category.id) }
            },
        )
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        binding.addButton.setOnClickListener { add(binding) }
        binding.nameInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                add(binding)
                true
            } else {
                false
            }
        }
        collectStarted {
            launch { viewModel.categories.collect { adapter.submitList(it) } }
            launch { viewModel.messages.collect { snack(it) } }
        }
    }

    private fun add(binding: FragmentAdminCategoriesBinding) {
        val name = binding.nameInput.text?.toString().orEmpty()
        if (name.isBlank()) {
            binding.nameLayout.error = getString(R.string.error_required)
            return
        }
        binding.nameLayout.error = null
        viewModel.add(name)
        binding.nameInput.text = null
    }

    private fun rename(category: Category) {
        val input = TextInputEditText(requireContext()).apply {
            id = R.id.renameInput
            setText(category.name)
            setSingleLine()
        }
        val field = TextInputLayout(requireContext()).apply {
            hint = getString(R.string.category_name)
            addView(input)
        }
        val frame = FrameLayout(requireContext()).apply {
            val side = (20 * resources.displayMetrics.density).toInt()
            setPadding(side, side / 2, side, 0)
            addView(field)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.rename_category)
            .setView(frame)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ -> viewModel.rename(category, input.text?.toString().orEmpty()) }
            .show()
    }
}

class AdminCategoriesViewModel(app: Application) : AndroidViewModel(app) {
    private val menu = (app as FursatApp).container.menu
    val categories = menu.categories
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun add(name: String) {
        viewModelScope.launch {
            val category = Category("cat_${UUID.randomUUID().toString().take(8)}", name.trim())
            menu.saveCategory(category).onFailure { _messages.emit(it.message ?: "Could not add the category") }
        }
    }

    fun rename(category: Category, name: String) {
        viewModelScope.launch {
            menu.saveCategory(category.copy(name = name.trim()))
                .onSuccess { _messages.emit("Category renamed") }
                .onFailure { _messages.emit(it.message ?: "Could not rename the category") }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            menu.deleteCategory(id).onFailure { _messages.emit(it.message ?: "Could not delete the category") }
        }
    }
}

private class CategoryManageAdapter(
    private val onRename: (Category) -> Unit,
    private val onDelete: (Category) -> Unit,
) : ListAdapter<Category, CategoryManageAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemManageCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemManageCategoryBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(category: Category) {
            binding.name.text = category.name
            binding.root.setOnClickListener { onRename(category) }
            binding.deleteButton.setOnClickListener { onDelete(category) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<Category>() {
            override fun areItemsTheSame(oldItem: Category, newItem: Category) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: Category, newItem: Category) = oldItem == newItem
        }
    }
}
