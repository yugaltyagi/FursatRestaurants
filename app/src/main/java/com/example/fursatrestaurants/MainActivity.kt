package com.example.fursatrestaurants

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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
import com.example.fursatrestaurants.notifications.StaffPushRegistration
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private var syncingNav = false
    private var registeredPushUid: String? = null
    private var registeringPushUid: String? = null
    private var permissionRequestedUid: String? = null
    private val container get() = (application as FursatApp).container
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val user = container.auth.current()
        if (granted && user?.role == UserRole.STAFF) {
            registerStaffPush(user.id)
        } else if (user?.role == UserRole.STAFF) {
            Toast.makeText(this, R.string.staff_notifications_needed, Toast.LENGTH_LONG).show()
        }
    }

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
                launch {
                    container.auth.session.collect { session ->
                        enforceAccess()
                        val user = (session as? Session.Ready)?.user
                        if (user?.role == UserRole.STAFF) {
                            prepareStaffNotifications(user.id)
                        } else {
                            registeredPushUid = null
                            registeringPushUid = null
                            permissionRequestedUid = null
                        }
                    }
                }
            }
        }
    }

    private fun prepareStaffNotifications(uid: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            if (permissionRequestedUid != uid) {
                permissionRequestedUid = uid
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return
        }
        registerStaffPush(uid)
    }

    private fun registerStaffPush(uid: String) {
        if (registeredPushUid == uid || registeringPushUid == uid) return
        registeringPushUid = uid
        lifecycleScope.launch {
            try {
                StaffPushRegistration.register(uid)
                registeredPushUid = uid
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, R.string.staff_notifications_setup_failed, Toast.LENGTH_LONG).show()
            } finally {
                if (registeringPushUid == uid) registeringPushUid = null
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
