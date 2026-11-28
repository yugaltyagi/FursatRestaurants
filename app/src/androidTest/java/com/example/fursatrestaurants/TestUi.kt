package com.example.fursatrestaurants

import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import android.widget.RatingBar
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.ViewActions.clearText
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.Visibility
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import com.example.fursatrestaurants.data.local.DemoAccounts
import org.hamcrest.Matcher

/** Small Espresso helpers. The app uses coroutine delays, so steps poll instead of relying on idling. */
object TestUi {
    private const val TIMEOUT = 10_000L

    fun launch(): ActivityScenario<MainActivity> = ActivityScenario.launch(MainActivity::class.java)

    fun waitFor(matcher: Matcher<View>, timeout: Long = TIMEOUT): ViewInteraction =
        poll(timeout) { onView(matcher).check(matches(isDisplayed())) }

    fun waitPresent(matcher: Matcher<View>, timeout: Long = TIMEOUT): ViewInteraction =
        poll(timeout) { onView(matcher).check(matches(withEffectiveVisibility(Visibility.VISIBLE))) }

    fun waitGone(matcher: Matcher<View>, timeout: Long = TIMEOUT) {
        poll(timeout) {
            try {
                onView(matcher).check(doesNotExist())
            } catch (_: Throwable) {
                onView(matcher).check(matches(withEffectiveVisibility(Visibility.GONE)))
            }
        }
    }

    fun tap(matcher: Matcher<View>) {
        waitPresent(matcher).perform(bringIntoView(), click())
    }

    fun selectCustomerTab(id: Int) {
        waitPresent(withId(R.id.bottomNav)).perform(object : ViewAction {
            override fun getConstraints(): Matcher<View> =
                isAssignableFrom(com.google.android.material.bottomnavigation.BottomNavigationView::class.java)
            override fun getDescription() = "select bottom navigation item $id"
            override fun perform(uiController: UiController, view: View) {
                (view as com.google.android.material.bottomnavigation.BottomNavigationView).selectedItemId = id
                uiController.loopMainThreadUntilIdle()
            }
        })
    }

    fun tapText(text: String) = tap(withText(text))

    fun tapDialog(text: String) {
        poll(TIMEOUT) { onView(withText(text)).inRoot(isDialog()).check(matches(isDisplayed())) }
            .perform(click())
    }

    fun type(id: Int, text: String) {
        waitPresent(withId(id)).perform(bringIntoView(), clearText(), replaceText(text), closeSoftKeyboard())
    }

    fun seeText(text: String, timeout: Long = TIMEOUT) = waitFor(withText(text), timeout)

    fun loginWithPassword(email: String, password: String) {
        waitFor(withId(R.id.staffModeButton), 15_000)
        waitPresent(withId(R.id.staffModeButton)).perform(bringIntoView(), click())
        type(R.id.identifierInput, email)
        type(R.id.passwordInput, password)
        tap(withId(R.id.loginButton))
    }

    fun loginCustomer() {
        waitFor(withId(R.id.otpButton), 15_000)
        tap(withId(R.id.otpButton))
        type(R.id.phoneInput, DemoAccounts.CUSTOMER_PHONE)
        tap(withId(R.id.sendButton))
        waitFor(withId(R.id.codeInput))
        type(R.id.codeInput, DemoAccounts.DEMO_OTP)
        tap(withId(R.id.verifyButton))
        seeText("Hello, Aarav")
    }

    fun loginStaff() {
        loginWithPassword(DemoAccounts.STAFF_EMAIL, DemoAccounts.STAFF_PASSWORD)
        waitFor(withId(R.id.orderList))
    }

    fun loginAdmin() {
        loginWithPassword(DemoAccounts.ADMIN_EMAIL, DemoAccounts.ADMIN_PASSWORD)
        waitFor(withId(R.id.tileFood))
    }

    fun logoutCustomer() {
        selectCustomerTab(R.id.profileFragment)
        tap(withId(R.id.logoutButton))
        tapDialog("Logout")
        waitFor(withId(R.id.staffModeButton))
    }

    fun openOrdersFromProfile() {
        selectCustomerTab(R.id.profileFragment)
        tap(withId(R.id.ordersCard))
    }

    fun logoutFromToolbar() {
        tap(withId(R.id.action_logout))
        tapDialog("Logout")
        waitFor(withId(R.id.staffModeButton))
    }

    fun setRating(stars: Float): ViewAction = object : ViewAction {
        override fun getConstraints(): Matcher<View> = isAssignableFrom(RatingBar::class.java)
        override fun getDescription() = "set rating to $stars"
        override fun perform(uiController: UiController, view: View) {
            (view as RatingBar).rating = stars
        }
    }

    /** Scrolls any scrolling parent (including NestedScrollView) so the view is on screen. */
    fun bringIntoView(): ViewAction = object : ViewAction {
        override fun getConstraints(): Matcher<View> = withEffectiveVisibility(Visibility.VISIBLE)
        override fun getDescription() = "bring view on screen"
        override fun perform(uiController: UiController, view: View) {
            view.requestRectangleOnScreen(Rect(0, 0, view.width, view.height), true)
            uiController.loopMainThreadForAtLeast(300)
        }
    }

    private fun poll(timeout: Long, check: () -> ViewInteraction): ViewInteraction {
        val end = SystemClock.uptimeMillis() + timeout
        var last: Throwable? = null
        while (SystemClock.uptimeMillis() < end) {
            try {
                return check()
            } catch (error: Throwable) {
                last = error
                Thread.sleep(150)
            }
        }
        throw AssertionError("Timed out after ${timeout}ms", last)
    }
}
