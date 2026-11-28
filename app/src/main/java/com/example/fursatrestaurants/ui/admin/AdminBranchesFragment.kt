package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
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
import com.example.fursatrestaurants.databinding.FragmentAdminListBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.snack
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.Locale

class AdminBranchesFragment : Fragment(R.layout.fragment_admin_list) {
    private val model: BranchAdminViewModel by viewModels()
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        binding.toolbar.back("Branches")
        binding.primaryButton.isVisible = true
        binding.primaryButton.text = "Add branch"
        binding.secondaryButton.isVisible = false
        val adapter = BranchAdapter { showEditor(it) }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        binding.emptyText.text = "Add your first branch to configure its menu and delivery area."
        binding.primaryButton.setOnClickListener { showEditor(null) }
        collectStarted {
            launch { model.branches.collect { adapter.submitList(it); binding.emptyText.isVisible = it.isEmpty() } }
            launch { model.messages.collect { snack(it) } }
        }
    }

    private fun showEditor(branch: Branch?) {
        val context = requireContext()
        val form = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(8, 4, 8, 0) }
        fun input(hint: String, value: String = ""): EditText = EditText(context).also {
            it.hint = hint; it.setText(value); form.addView(it)
        }
        val name = input("Branch name", branch?.name.orEmpty())
        val address = input("Full branch address", branch?.address.orEmpty())
        val latitude = input("Map latitude (required to serve orders)", branch?.latitude?.toString().orEmpty())
        val longitude = input("Map longitude", branch?.longitude?.toString().orEmpty())
        val radius = input("Delivery radius in km", branch?.deliveryRadiusKm?.toString() ?: "5")
        MaterialAlertDialogBuilder(context)
            .setTitle(if (branch == null) "Add branch" else "Edit branch")
            .setView(form)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val stableId = branch?.id ?: slug(name.text.toString())
                model.save(Branch(
                    id = stableId,
                    name = name.text.toString().trim(),
                    address = address.text.toString().trim(),
                    latitude = latitude.text.toString().toDoubleOrNull(),
                    longitude = longitude.text.toString().toDoubleOrNull(),
                    deliveryRadiusKm = radius.text.toString().toDoubleOrNull() ?: 5.0,
                    isActive = branch?.isActive ?: true,
                ))
            }.show()
    }

    private fun slug(value: String) = value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "branch_${System.currentTimeMillis()}" }
}

private class BranchAdapter(private val click: (Branch) -> Unit) : RecyclerView.Adapter<BranchHolder>() {
    private var data = emptyList<Branch>()
    fun submitList(list: List<Branch>) { data = list; notifyDataSetChanged() }
    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): BranchHolder = BranchHolder(MaterialCardView(parent.context).apply {
        radius = 28f; cardElevation = 2f; useCompatPadding = true
        addView(LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 18, 24, 18) })
        layoutParams = RecyclerView.LayoutParams(-1, -2).apply { bottomMargin = 12 }
    })
    override fun getItemCount() = data.size
    override fun onBindViewHolder(holder: BranchHolder, position: Int) = holder.bind(data[position], click)
}

private class BranchHolder(private val card: MaterialCardView) : RecyclerView.ViewHolder(card) {
    fun bind(branch: Branch, click: (Branch) -> Unit) {
        val column = card.getChildAt(0) as LinearLayout
        column.removeAllViews()
        column.addView(TextView(card.context).apply { text = branch.name; textSize = 18f; setTypeface(typeface, android.graphics.Typeface.BOLD) })
        column.addView(TextView(card.context).apply {
            text = buildString {
                append(branch.address)
                append("\nDelivery radius: ${branch.deliveryRadiusKm} km")
                append(if (branch.isConfigured) "\nMap pin configured" else "\nAdd map coordinates before taking orders")
                append(if (branch.isActive) "\nAccepting orders" else "\nPaused")
            }
            textSize = 14f; setPadding(0, 8, 0, 4)
        })
        card.setOnClickListener { click(branch) }
    }
}

class BranchAdminViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as FursatApp).container.branches
    val branches = repo.branches
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    fun save(branch: Branch) { viewModelScope.launch { repo.saveBranch(branch).onFailure { _messages.emit(it.message ?: "Could not save branch") } } }
}
