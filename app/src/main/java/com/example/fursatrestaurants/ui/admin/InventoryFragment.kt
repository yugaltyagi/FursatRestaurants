package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Branch
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.InventoryStock
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.FragmentAdminListBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.snack
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class InventoryFragment : Fragment(R.layout.fragment_admin_list) {
    private val model: InventoryViewModel by viewModels()
    private var selectedBranchId: String? = null
    private var inventoryBackCallback: OnBackPressedCallback? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        binding.toolbar.back("Branch Inventory")
        binding.primaryButton.isVisible = false
        binding.secondaryButton.isVisible = false
        binding.emptyText.text = "Choose a kitchen to view its inventory."

        val branchAdapter = KitchenAdapter { branch ->
            selectedBranchId = branch.id
            showKitchen(binding, branch)
        }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = branchAdapter

        binding.toolbar.setNavigationOnClickListener {
            if (selectedBranchId != null) {
                selectedBranchId = null
                inventoryBackCallback?.isEnabled = false
                binding.toolbar.title = "Branch Inventory"
                binding.list.adapter = branchAdapter
                binding.primaryButton.isVisible = false
                binding.emptyText.text = "Choose a kitchen to view its inventory."
                renderKitchens(binding, branchAdapter, model.branches.value)
            } else {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
        }
        inventoryBackCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                selectedBranchId = null
                isEnabled = false
                binding.toolbar.title = "Branch Inventory"
                binding.list.adapter = branchAdapter
                binding.primaryButton.isVisible = false
                binding.emptyText.text = "Choose a kitchen to view its inventory."
                renderKitchens(binding, branchAdapter, model.branches.value)
            }
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, inventoryBackCallback!!)

        collectStarted {
            launch {
                model.branches.collect { branches ->
                    if (selectedBranchId == null) renderKitchens(binding, branchAdapter, branches)
                    else branches.firstOrNull { it.id == selectedBranchId }?.let { showKitchen(binding, it) }
                }
            }
            launch {
                model.rows.collect {
                    if (selectedBranchId == null) renderKitchens(binding, branchAdapter, model.branches.value)
                    else model.branches.value.firstOrNull { it.id == selectedBranchId }?.let { showKitchen(binding, it) }
                }
            }
            launch { model.messages.collect { snack(it) } }
        }
    }

    private fun renderKitchens(binding: FragmentAdminListBinding, adapter: KitchenAdapter, branches: List<Branch>) {
        val visible = branches
            .filter { model.isAdmin || it.id == model.ownBranchId }
            .sortedWith(compareBy<Branch> { when (it.id) {
                Branch.SIDDHARTH_ID -> 0
                Branch.DEFAULT_ID -> 1
                else -> 2
            } }.thenBy { it.name })
        adapter.submitList(visible, model.rows.value)
        binding.emptyText.isVisible = visible.isEmpty()
        if (visible.isEmpty()) binding.emptyText.text = "Ask an admin to assign your account to a kitchen."
    }

    private fun showKitchen(binding: FragmentAdminListBinding, branch: Branch) {
        inventoryBackCallback?.isEnabled = true
        binding.toolbar.title = "${branch.name} Kitchen"
        val adapter = StockAdapter(
            onToggle = { row ->
                val newCount = if (row.stock.availablePortions > 0) 0 else 1
                model.save(row.stock.branchId, row.stock.foodId, newCount, row.stock.lowStockThreshold)
            },
            onDelete = { row -> confirmDelete(row) },
            onEdit = { row -> showStockEditor(row.branch, row.food, row.stock) },
        )
        binding.list.adapter = adapter
        binding.primaryButton.isVisible = true
        binding.primaryButton.text = "Add Item"
        binding.primaryButton.setOnClickListener { showAddItem(branch) }
        val rows = model.rows.value.filter { it.branch.id == branch.id }
        adapter.submitList(rows)
        binding.emptyText.text = "No inventory items for ${branch.name} yet. Tap Add Item to start."
        binding.emptyText.isVisible = rows.isEmpty()
    }

    private fun showAddItem(branch: Branch) {
        val foods = model.foodsFor(branch.id).filter { food -> model.rows.value.none { it.branch.id == branch.id && it.food.id == food.id } }
        if (foods.isEmpty()) {
            snack("All menu items for ${branch.name} are already in inventory")
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Add item to ${branch.name}")
            .setItems(foods.map { it.name }.toTypedArray()) { _, which -> showStockEditor(branch, foods[which], null) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showStockEditor(branch: Branch, food: FoodItem, existing: InventoryStock?) {
        val context = requireContext()
        val form = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(8, 0, 8, 0) }
        val portions = EditText(context).apply {
            hint = "Quantity in stock"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(existing?.availablePortions?.takeIf { it > 0 }?.toString() ?: if (existing == null) "1" else "0")
        }
        form.addView(portions)
        MaterialAlertDialogBuilder(context)
            .setTitle("${food.name} · ${branch.name}")
            .setMessage("Enter the available quantity. Set it to 0 to mark this item out of stock.")
            .setView(form)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val count = portions.text.toString().toIntOrNull()
                if (count == null) snack("Enter a valid quantity")
                else model.save(branch.id, food.id, count, existing?.lowStockThreshold ?: 5)
            }
            .show()
    }

    private fun confirmDelete(row: StockRow) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete ${row.food.name}?")
            .setMessage("This removes the item from ${row.branch.name} inventory and marks it unavailable to customers.")
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton("Delete") { _, _ -> model.delete(row.stock) }
            .show()
    }
}

data class StockRow(val stock: InventoryStock, val branch: Branch, val food: FoodItem)

private class KitchenAdapter(private val click: (Branch) -> Unit) : RecyclerView.Adapter<KitchenHolder>() {
    private var branches = emptyList<Branch>()
    private var rows = emptyList<StockRow>()
    fun submitList(branches: List<Branch>, rows: List<StockRow>) { this.branches = branches; this.rows = rows; notifyDataSetChanged() }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = KitchenHolder(kitchenCard(parent))
    override fun getItemCount() = branches.size
    override fun onBindViewHolder(holder: KitchenHolder, position: Int) = holder.bind(branches[position], rows, click)
}

private class KitchenHolder(private val card: MaterialCardView) : RecyclerView.ViewHolder(card) {
    fun bind(branch: Branch, allRows: List<StockRow>, click: (Branch) -> Unit) {
        val box = card.getChildAt(0) as LinearLayout
        box.removeAllViews()
        val kitchenRows = allRows.filter { it.branch.id == branch.id }
        val available = kitchenRows.count { it.stock.availablePortions > 0 }
        box.addView(TextView(card.context).apply { text = "${branch.name} Kitchen"; textSize = 19f; setTypeface(typeface, android.graphics.Typeface.BOLD) })
        box.addView(TextView(card.context).apply {
            text = "${kitchenRows.size} items · $available in stock\nTap to manage inventory"
            textSize = 14f; setPadding(0, 8, 0, 0); setTextColor(context.getColor(R.color.muted))
        })
        card.setOnClickListener { click(branch) }
    }
}

private class StockAdapter(
    private val onToggle: (StockRow) -> Unit,
    private val onDelete: (StockRow) -> Unit,
    private val onEdit: (StockRow) -> Unit,
) : RecyclerView.Adapter<StockHolder>() {
    private var items = emptyList<StockRow>()
    fun submitList(rows: List<StockRow>) { items = rows; notifyDataSetChanged() }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = StockHolder(kitchenCard(parent))
    override fun getItemCount() = items.size
    override fun onBindViewHolder(holder: StockHolder, position: Int) = holder.bind(items[position], onToggle, onDelete, onEdit)
}

private class StockHolder(private val card: MaterialCardView) : RecyclerView.ViewHolder(card) {
    fun bind(row: StockRow, onToggle: (StockRow) -> Unit, onDelete: (StockRow) -> Unit, onEdit: (StockRow) -> Unit) {
        val box = card.getChildAt(0) as LinearLayout
        box.removeAllViews()
        box.addView(TextView(card.context).apply { text = row.food.name; textSize = 17f; setTypeface(typeface, android.graphics.Typeface.BOLD) })
        val inStock = row.stock.availablePortions > 0
        val lowStock = inStock && row.stock.availablePortions <= row.stock.lowStockThreshold
        box.addView(TextView(card.context).apply {
            text = when {
                !inStock -> "OUT OF STOCK"
                lowStock -> "LOW STOCK · ${row.stock.availablePortions} left (alert at ${row.stock.lowStockThreshold})"
                else -> "IN STOCK · ${row.stock.availablePortions} available"
            }
            textSize = 14f; setPadding(0, 6, 0, 8)
            setTextColor(context.getColor(if (inStock && !lowStock) R.color.success else R.color.orange_dark))
        })
        val actions = LinearLayout(card.context).apply { orientation = LinearLayout.HORIZONTAL }
        fun action(label: String, click: () -> Unit) = MaterialButton(card.context).apply {
            text = label
            textSize = 11f
            setOnClickListener { click() }
        }
        val actionParams = { LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 4 } }
        actions.addView(action(if (inStock) "Out" else "In Stock") { onToggle(row) }, actionParams())
        actions.addView(action("Edit") { onEdit(row) }, actionParams())
        actions.addView(action("Delete") { onDelete(row) }, actionParams())
        box.addView(actions)
        card.setOnClickListener { onEdit(row) }
    }
}

private fun kitchenCard(parent: ViewGroup) = MaterialCardView(parent.context).apply {
    radius = 24f
    cardElevation = 2f
    useCompatPadding = true
    addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(22, 17, 22, 17) })
    layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = 10 }
}

class InventoryViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    private val currentUser = container.auth.current()
    val isAdmin: Boolean = currentUser?.role == UserRole.ADMIN
    val ownBranchId: String? = currentUser?.branchId
    val branches = container.branches.branches
    val rows = combine(container.branches.inventory, branches, container.menu.foods) { stocks, allBranches, foods ->
        stocks.mapNotNull { stock ->
            val branch = allBranches.firstOrNull { it.id == stock.branchId } ?: return@mapNotNull null
            val food = foods.firstOrNull { it.id == stock.foodId } ?: return@mapNotNull null
            StockRow(stock, branch, food)
        }.sortedBy { it.food.name }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val foods = container.menu.foods
    fun foodsFor(branchId: String): List<FoodItem> = foods.value.filter { branchId in it.branchIds }.sortedBy { it.name }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun save(branchId: String, foodId: String, portions: Int, threshold: Int) {
        viewModelScope.launch {
            container.branches.saveStock(branchId, foodId, portions, threshold)
                .onSuccess { _messages.emit("Inventory updated") }
                .onFailure { _messages.emit(it.message ?: "Could not update inventory") }
        }
    }

    fun delete(stock: InventoryStock) {
        viewModelScope.launch {
            container.branches.deleteStock(stock)
                .onSuccess { _messages.emit("Item removed from inventory") }
                .onFailure { _messages.emit(it.message ?: "Could not delete item") }
        }
    }
}
