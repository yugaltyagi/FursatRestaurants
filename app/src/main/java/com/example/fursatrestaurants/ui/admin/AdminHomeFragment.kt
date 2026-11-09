package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.FragmentAdminHomeBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.fursat
import com.example.fursatrestaurants.ui.common.goRoot
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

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
        collectStarted {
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
}
