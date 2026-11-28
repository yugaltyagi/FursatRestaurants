package com.example.fursatrestaurants

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.Insets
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
import com.example.fursatrestaurants.notifications.OrderAlertPushRegistration
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController
    private var syncingNav = false
    private var registeredOrderAlertsUid: String? = null
    private var registeringOrderAlertsUid: String? = null
    private var registeredCustomerOrdersUid: String? = null
    private var registeringCustomerOrdersUid: String? = null
    private var customerOrderNotificationsDisabledUid: String? = null
    private var permissionRequestedUid: String? = null
    private var systemBarInsets: Insets = Insets.NONE
    private var imeBottomInset: Int = 0
    private val container get() = (application as FursatApp).container
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val user = container.auth.current()
        if (granted && user != null && user.role in ORDER_ALERT_ROLES) {
            registerOrderAlertDevice(user.id)
        } else if (user != null && user.role in ORDER_ALERT_ROLES) {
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
            val safeTypes = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            systemBarInsets = insets.getInsets(safeTypes)
            imeBottomInset = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            applyWindowInsets()
            insets
        }

        navController = (supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment).navController
        if (intent?.action == Intent.ACTION_VIEW) navController.handleDeepLink(intent)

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
            val wasNavVisible = binding.bottomNav.isVisible
            if (showNav && !wasNavVisible) {
                binding.bottomNav.alpha = 0f
                binding.bottomNav.translationY = 12f
                binding.bottomNav.isVisible = true
                binding.bottomNav.animate().alpha(1f).translationY(0f).setDuration(180L).start()
            } else if (!showNav) {
                binding.bottomNav.animate().cancel()
                binding.bottomNav.isVisible = false
            }
            applyWindowInsets()
            binding.navHost.animate().cancel()
            binding.navHost.alpha = 0f
            binding.navHost.translationY = 8f
            binding.navHost.animate().alpha(1f).translationY(0f).setDuration(200L).start()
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
                        when {
                            user?.role == UserRole.CUSTOMER -> {
                                prepareCustomerOrderNotifications(user.id)
                                registeredOrderAlertsUid = null
                                registeringOrderAlertsUid = null
                                permissionRequestedUid = null
                            }
                            user != null && user.role in ORDER_ALERT_ROLES -> {
                                prepareOrderAlertNotifications(user.id)
                                registeredCustomerOrdersUid = null
                                registeringCustomerOrdersUid = null
                                customerOrderNotificationsDisabledUid = null
                            }
                            else -> {
                                registeredCustomerOrdersUid = null
                                registeringCustomerOrdersUid = null
                                customerOrderNotificationsDisabledUid = null
                                registeredOrderAlertsUid = null
                                registeringOrderAlertsUid = null
                                permissionRequestedUid = null
                            }
                        }
                    }
                }
            }
        }
    }

    /** Keeps fragment actions clear of gesture bars, three-button navigation and display cutouts. */
    private fun applyWindowInsets() {
        if (!::binding.isInitialized) return
        binding.root.updatePadding(left = systemBarInsets.left, right = systemBarInsets.right)
        val bottomNavVisible = binding.bottomNav.isVisible
        binding.navHost.updatePadding(
            top = systemBarInsets.top,
            bottom = if (bottomNavVisible) 0 else maxOf(systemBarInsets.bottom, imeBottomInset),
        )
        binding.bottomNav.updatePadding(bottom = if (bottomNavVisible) systemBarInsets.bottom else 0)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (::navController.isInitialized && intent.action == Intent.ACTION_VIEW) {
            navController.handleDeepLink(intent)
        }
    }

    override fun onResume() {
        super.onResume()
        container.auth.current()
            ?.takeIf { it.role == UserRole.CUSTOMER }
            ?.let { prepareCustomerOrderNotifications(it.id) }
    }

    private fun prepareOrderAlertNotifications(uid: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            if (permissionRequestedUid != uid) {
                permissionRequestedUid = uid
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return
        }
        registerOrderAlertDevice(uid)
    }

    private fun registerOrderAlertDevice(uid: String) {
        if (registeredOrderAlertsUid == uid || registeringOrderAlertsUid == uid) return
        registeringOrderAlertsUid = uid
        lifecycleScope.launch {
            try {
                OrderAlertPushRegistration.register(uid, UserRole.STAFF)
                registeredOrderAlertsUid = uid
            } catch (_: Exception) {
                Toast.makeText(this@MainActivity, R.string.staff_notifications_setup_failed, Toast.LENGTH_LONG).show()
            } finally {
                if (registeringOrderAlertsUid == uid) registeringOrderAlertsUid = null
            }
        }
    }

    private fun prepareCustomerOrderNotifications(uid: String) {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            registeredCustomerOrdersUid = null
            if (customerOrderNotificationsDisabledUid != uid) {
                customerOrderNotificationsDisabledUid = uid
                lifecycleScope.launch {
                    runCatching { OrderAlertPushRegistration.unregisterCustomer(uid) }
                }
            }
            return
        }
        customerOrderNotificationsDisabledUid = null
        if (registeredCustomerOrdersUid == uid || registeringCustomerOrdersUid == uid) return
        registeringCustomerOrdersUid = uid
        lifecycleScope.launch {
            try {
                OrderAlertPushRegistration.register(uid, UserRole.CUSTOMER)
                registeredCustomerOrdersUid = uid
            } catch (_: Exception) {
                // Status notifications remain optional; the customer can still track orders in the app.
            } finally {
                if (registeringCustomerOrdersUid == uid) registeringCustomerOrdersUid = null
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
        val CUSTOMER_TABS = setOf(R.id.homeFragment, R.id.cartFragment, R.id.profileFragment)
        val ORDER_ALERT_ROLES = setOf(UserRole.STAFF, UserRole.ADMIN)
        val AUTH_SCREENS = setOf(R.id.splashFragment, R.id.loginFragment, R.id.signupFragment, R.id.otpFragment)
        val STAFF_SCREENS = setOf(R.id.staffOrdersFragment, R.id.staffDetailFragment, R.id.inventoryFragment)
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
            R.id.adminBranchesFragment,
            R.id.inventoryFragment,
        )
    }
}
