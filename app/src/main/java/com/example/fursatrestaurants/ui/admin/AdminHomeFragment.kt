package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.Branch
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.FragmentAdminHomeBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.fursat
import com.example.fursatrestaurants.ui.common.goRoot
import com.example.fursatrestaurants.ui.common.snack
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminHomeFragment : Fragment(R.layout.fragment_admin_home) {
    private val viewModel: AdminHomeViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminHomeBinding.bind(view)
        binding.toolbar.setOnMenuItemClickListener {
            if (it.itemId == R.id.action_logout) {
                confirm(getString(R.string.logout_title), getString(R.string.logout_message), getString(R.string.logout)) {
                    fursat().auth.logout()
                    goRoot(R.id.otpFragment)
                }
                true
            } else {
                false
            }
        }
        binding.tileFood.setOnClickListener { findNavController().navigate(R.id.adminFoodFragment) }
        binding.tileCategories.setOnClickListener { findNavController().navigate(R.id.adminCategoriesFragment) }
        binding.tileOrders.setOnClickListener { findNavController().navigate(R.id.adminOrdersFragment) }
        binding.tileCustomers.setOnClickListener { findNavController().navigate(R.id.adminCustomersFragment) }
        binding.tileStaff.setOnClickListener { findNavController().navigate(R.id.adminStaffFragment) }
        binding.tilePayments.setOnClickListener { findNavController().navigate(R.id.adminPaymentsFragment) }
        binding.tileFeedback.setOnClickListener { findNavController().navigate(R.id.adminFeedbackFragment) }
        binding.tileBranches.setOnClickListener { findNavController().navigate(R.id.adminBranchesFragment) }
        binding.tileInventory.setOnClickListener { findNavController().navigate(R.id.inventoryFragment) }
        collectStarted {
            launch {
                viewModel.stats.collect { stats ->
                    binding.greeting.text = getString(R.string.hello_name, stats.name)
                    binding.countFood.text = stats.foods.toString()
                    binding.countCategories.text = stats.categories.toString()
                    binding.countOrders.text = stats.orders.toString()
                    binding.countCustomers.text = stats.customers.toString()
                    binding.countStaff.text = stats.staff.toString()
                    binding.countPayments.text = stats.orders.toString()
                    binding.countFeedback.text = stats.feedback.toString()
                }
            }
            launch { viewModel.branches.collect { renderBranchToggles(binding, it) } }
            launch {
                viewModel.messages.collect { message ->
                    snack(message)
                    renderBranchToggles(binding, viewModel.branches.value)
                }
            }
        }
    }

    private fun renderBranchToggles(binding: FragmentAdminHomeBinding, branches: List<Branch>) {
        val context = requireContext()
        val list = binding.branchSwitchList
        list.removeAllViews()
        branches.sortedBy { it.name }.forEachIndexed { index, branch ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 14, 0, 14)
            }
            val textColumn = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val title = TextView(context).apply {
                text = if (branch.name.contains("branch", ignoreCase = true)) branch.name else "${branch.name} Branch"
                setTextColor(context.getColor(R.color.ink))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val status = TextView(context).apply {
                text = getString(if (branch.isActive) R.string.branch_status_accepting else R.string.branch_status_paused)
                setTextColor(context.getColor(if (branch.isActive) R.color.success else R.color.muted))
                textSize = 12f
                setPadding(0, 2, 0, 0)
            }
            textColumn.addView(title)
            textColumn.addView(status)
            row.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(TextView(context).apply {
                text = getString(R.string.branch_toggle_off)
                textSize = 12f
                setTextColor(context.getColor(if (branch.isActive) R.color.muted else R.color.orange_dark))
                setPadding(0, 0, 4, 0)
            })
            val toggle = SwitchMaterial(context).apply {
                isChecked = branch.isActive
                contentDescription = title.text.toString()
                setOnCheckedChangeListener { button, isChecked ->
                    button.isEnabled = false
                    viewModel.setBranchAcceptingOrders(branch, isChecked)
                }
            }
            row.addView(toggle)
            row.addView(TextView(context).apply {
                text = getString(R.string.branch_toggle_on)
                textSize = 12f
                setTextColor(context.getColor(if (branch.isActive) R.color.orange_dark else R.color.muted))
                setPadding(4, 0, 0, 0)
            })
            list.addView(row)
            if (index < branches.lastIndex) {
                list.addView(View(context).apply { setBackgroundColor(context.getColor(R.color.line)) }, LinearLayout.LayoutParams(-1, resources.getDimensionPixelSize(R.dimen.address_card_stroke)))
            }
        }
        list.isVisible = branches.isNotEmpty()
    }
}

data class AdminStats(
    val name: String,
    val foods: Int,
    val categories: Int,
    val orders: Int,
    val customers: Int,
    val staff: Int,
    val feedback: Int,
)

class AdminHomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    private val branchRepository = container.branches
    val branches = branchRepository.branches
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()
    val stats = combine(
        container.menu.foods,
        container.menu.categories,
        container.orders.orders,
        container.auth.users,
        container.auth.session,
    ) { foods, categories, orders, users, session ->
        val name = (session as? Session.Ready)?.user?.name?.substringBefore(" ") ?: "Admin"
        AdminStats(
            name = name,
            foods = foods.size,
            categories = categories.size,
            orders = orders.size,
            customers = users.count { it.role == UserRole.CUSTOMER },
            staff = users.count { it.role == UserRole.STAFF },
            feedback = orders.count { it.rating != null },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdminStats("Admin", 0, 0, 0, 0, 0, 0))

    fun setBranchAcceptingOrders(branch: Branch, accepting: Boolean) {
        viewModelScope.launch {
            branchRepository.saveBranch(branch.copy(isActive = accepting))
                .onSuccess {
                    _messages.emit(getApplication<Application>().getString(
                        if (accepting) R.string.branch_now_accepting else R.string.branch_now_paused,
                        branch.name,
                    ))
                }
                .onFailure { _messages.emit(it.message ?: "Could not update branch order status") }
        }
    }
}
