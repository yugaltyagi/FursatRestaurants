package com.example.fursatrestaurants

import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.example.fursatrestaurants.TestUi.launch
import com.example.fursatrestaurants.TestUi.loginCustomer
import com.example.fursatrestaurants.TestUi.openOrdersFromProfile
import com.example.fursatrestaurants.TestUi.loginStaff
import com.example.fursatrestaurants.TestUi.logoutCustomer
import com.example.fursatrestaurants.TestUi.logoutFromToolbar
import com.example.fursatrestaurants.TestUi.seeText
import com.example.fursatrestaurants.TestUi.tap
import com.example.fursatrestaurants.TestUi.type
import com.example.fursatrestaurants.TestUi.waitFor
import com.example.fursatrestaurants.TestUi.waitPresent
import com.example.fursatrestaurants.data.local.DemoAccounts
import com.example.fursatrestaurants.data.model.OrderStatus
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class StaffFlowTest {
    private val container get() = ApplicationProvider.getApplicationContext<FursatApp>().container

    private fun orderRow(id: String) = allOf(withId(R.id.orderId), withText(id))

    private fun advanceTo(label: String) {
        waitFor(allOf(withId(R.id.advanceButton), withText("Mark as $label"), isEnabled()))
        tap(withId(R.id.advanceButton))
        seeText("Status updated")
    }

    @Test
    fun kitchenQueueListsActiveAndCompletedOrders() {
        launch().use {
            loginStaff()
            waitFor(withText("Kitchen queue"))
            waitFor(orderRow("FR9P3L7A"))
            waitFor(withText("Completed"))
            waitPresent(orderRow("FR4K8M2Q"))
        }
    }

    @Test
    fun staffMovesOrderThroughEveryStatusAndCustomerSeesIt() {
        launch().use {
            loginStaff()
            tap(orderRow("FR9P3L7A"))
            waitFor(allOf(withId(R.id.customerName), withText("Aarav Mehta")))
            waitFor(allOf(withId(R.id.customerPhone), withText("9876543210")))
            waitPresent(withText("1 × Hyderabadi Biryani (Raita)\n1 × Mango Lassi"))
            advanceTo("Ready")
            advanceTo("Out for delivery")
            advanceTo("Delivered")
            waitFor(allOf(withId(R.id.advanceButton), withText("This order is delivered")))
            onView(withId(R.id.advanceButton)).check(matches(not(isEnabled())))
            assertEquals(OrderStatus.DELIVERED, container.orders.order("FR9P3L7A")?.status)
            pressBack()
            waitFor(withText("Completed"))
            logoutFromToolbar()

            loginCustomer()
            openOrdersFromProfile()
            waitFor(withText("Previous orders"))
            tap(orderRow("FR9P3L7A"))
            waitFor(allOf(withId(R.id.status), withText("Delivered")))
            waitFor(withId(R.id.rateButton))
        }
    }

    @Test
    fun newCustomerOrderReachesKitchenAndStatusFlowsBack() {
        launch().use {
            loginCustomer()
            type(R.id.searchInput, "Masala Chai")
            waitFor(allOf(withId(R.id.foodName), withText("Masala Chai")))
            tap(withId(R.id.addButton))
            tap(withId(R.id.viewCartButton))
            tap(withId(R.id.checkoutButton))
            tap(withId(R.id.placeOrderButton))
            waitFor(withText("Order placed"))
            val newId = container.orders.orders.value
                .first { it.userId == DemoAccounts.CUSTOMER_ID && it.status == OrderStatus.RECEIVED }.id
            tap(withId(R.id.homeButton))
            logoutCustomer()

            loginStaff()
            waitFor(withText("Kitchen queue"))
            waitFor(allOf(withId(R.id.status), withText("Received")))
            tap(orderRow(newId))
            waitFor(withText("1 × Masala Chai"))
            advanceTo("Preparing")
            pressBack()
            logoutFromToolbar()

            loginCustomer()
            openOrdersFromProfile()
            tap(orderRow(newId))
            waitFor(allOf(withId(R.id.status), withText("Preparing")))
        }
    }

    @Test
    fun staffCannotOpenCustomerOrAdminScreens() {
        launch().use { scenario ->
            loginStaff()
            navigate(scenario, R.id.adminHomeFragment)
            waitFor(withId(R.id.orderList))
            navigate(scenario, R.id.cartFragment)
            waitFor(withId(R.id.orderList))
            onView(withId(R.id.viewCartButton)).check(matches(not(isDisplayed())))
        }
    }

    @Test
    fun customerCannotOpenKitchenOrAdminScreens() {
        launch().use { scenario ->
            loginCustomer()
            navigate(scenario, R.id.staffOrdersFragment)
            seeText("Hello, Aarav")
            navigate(scenario, R.id.adminFoodFragment)
            seeText("Hello, Aarav")
        }
    }

    @Test
    fun signedOutUserIsSentToLogin() {
        launch().use { scenario ->
            waitFor(withId(R.id.staffModeButton), 15_000)
            navigate(scenario, R.id.homeFragment)
            waitFor(withId(R.id.staffModeButton))
        }
    }

    private fun navigate(scenario: ActivityScenario<MainActivity>, destination: Int) {
        scenario.onActivity { activity ->
            val host = activity.supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
            host.navController.navigate(destination)
        }
    }
}
