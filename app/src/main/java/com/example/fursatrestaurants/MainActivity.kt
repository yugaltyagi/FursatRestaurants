package com.example.fursatrestaurants

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private var syncingNav = false
    private val container get() = (application as FursatApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val insetsController = WindowCompat.getInsetsController(window, binding.root)
        insetsController.isAppearanceLightStatusBars = true
        insetsController.isAppearanceLightNavigationBars = true

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.navHost.updatePadding(top = bars.top)
            binding.bottomNav.updatePadding(bottom = bars.bottom)
            insets
        }

        navController = (supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment).navController

        binding.bottomNav.setOnItemSelectedListener { item ->
            if (syncingNav) return@setOnItemSelectedListener true
            if (item.itemId == R.id.homeFragment) {
                navController.popBackStack(R.id.homeFragment, false)
            } else if (navController.currentDestination?.id != item.itemId) {
                val options = NavOptions.Builder()
                    .setPopUpTo(R.id.homeFragment, false)
                    .setLaunchSingleTop(true)
                    .build()
                navController.navigate(item.itemId, null, options)
            }
            true
        }
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val showNav = destination.id in CUSTOMER_TABS
            binding.bottomNav.isVisible = showNav
            if (showNav && binding.bottomNav.selectedItemId != destination.id) {
                syncingNav = true
                binding.bottomNav.selectedItemId = destination.id
                syncingNav = false
            }
            binding.root.post { enforceAccess() }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    container.cart.items.collect { items ->
                        val count = items.sumOf { it.quantity }
                        val badge = binding.bottomNav.getOrCreateBadge(R.id.cartFragment)
                        badge.isVisible = count > 0
                        badge.number = count
                        badge.backgroundColor = getColor(R.color.orange)
                    }
                }
                launch { container.auth.session.collect { enforceAccess() } }
            }
        }
    }

    /** Sends signed-out users to login and keeps each role inside its own screens. */
    private fun enforceAccess() {
        val destination = navController.currentDestination?.id ?: return
        if (destination in AUTH_SCREENS) return
        val target = when (val session = container.auth.session.value) {
            Session.Loading -> return
            Session.SignedOut -> R.id.otpFragment
            is Session.Ready -> when (session.user.role) {
                UserRole.CUSTOMER -> if (destination in STAFF_SCREENS || destination in ADMIN_SCREENS) R.id.homeFragment else return
                UserRole.STAFF -> if (destination in STAFF_SCREENS) return else R.id.staffOrdersFragment
                UserRole.ADMIN -> if (destination in ADMIN_SCREENS) return else R.id.adminHomeFragment
            }
        }
        val options = NavOptions.Builder()
            .setPopUpTo(navController.graph.id, true)
            .setLaunchSingleTop(true)
            .build()
        navController.navigate(target, null, options)
    }

    private companion object {
        val CUSTOMER_TABS = setOf(R.id.homeFragment, R.id.ordersFragment, R.id.cartFragment, R.id.profileFragment)
        val AUTH_SCREENS = setOf(R.id.splashFragment, R.id.loginFragment, R.id.signupFragment, R.id.otpFragment)
        val STAFF_SCREENS = setOf(R.id.staffOrdersFragment, R.id.staffDetailFragment)
        val ADMIN_SCREENS = setOf(
            R.id.adminHomeFragment,
            R.id.adminFoodFragment,
            R.id.adminFoodEditFragment,
            R.id.adminCategoriesFragment,
            R.id.adminOrdersFragment,
            R.id.adminCustomersFragment,
            R.id.adminStaffFragment,
            R.id.adminPaymentsFragment,
            R.id.adminFeedbackFragment,
        )
    }
}
