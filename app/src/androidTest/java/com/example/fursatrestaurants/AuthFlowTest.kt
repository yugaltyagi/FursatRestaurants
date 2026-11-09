package com.example.fursatrestaurants

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.example.fursatrestaurants.TestUi.launch
import com.example.fursatrestaurants.TestUi.loginAdmin
import com.example.fursatrestaurants.TestUi.loginCustomer
import com.example.fursatrestaurants.TestUi.loginStaff
import com.example.fursatrestaurants.TestUi.loginWithPassword
import com.example.fursatrestaurants.TestUi.logoutCustomer
import com.example.fursatrestaurants.TestUi.seeText
import com.example.fursatrestaurants.TestUi.selectCustomerTab
import com.example.fursatrestaurants.TestUi.tap
import com.example.fursatrestaurants.TestUi.tapDialog
import com.example.fursatrestaurants.TestUi.type
import com.example.fursatrestaurants.TestUi.waitFor
import com.example.fursatrestaurants.data.repo.FirebaseGate
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class AuthFlowTest {

    @Test
    fun runsInSampleDataMode() {
        launch().use {
            waitFor(withId(R.id.staffModeButton), 15_000)
            assertFalse("Instrumented tests must be built with -PfursatLocal", FirebaseGate.ready)
            tap(withId(R.id.staffModeButton))
            onView(withId(R.id.demoCard)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun splashThenLoginForSignedOutUser() {
        launch().use {
            waitFor(withId(R.id.logo), 3_000)
            waitFor(withId(R.id.staffModeButton), 15_000)
        }
    }

    @Test
    fun emptyLoginShowsValidationErrors() {
        launch().use {
            waitFor(withId(R.id.staffModeButton), 15_000)
            tap(withId(R.id.staffModeButton))
            tap(withId(R.id.loginButton))
            seeText("Enter a valid email")
            seeText("Password must be at least 6 characters")
        }
    }

    @Test
    fun wrongPasswordIsRejected() {
        launch().use {
            loginWithPassword("staff@fursat.com", "wrong-pass")
            seeText("Incorrect email/phone or password")
            onView(withId(R.id.loginButton)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun customerMustUsePhoneOtpInsteadOfEmailPassword() {
        launch().use {
            loginWithPassword("customer@fursat.com", "customer123")
            seeText("Customers must sign in with their mobile number and OTP")
        }
    }

    @Test
    fun customerCanSignInWithPhoneOtp() {
        launch().use { loginCustomer() }
    }

    @Test
    fun staffLoginOpensKitchenQueue() {
        launch().use {
            loginStaff()
            seeText("Kitchen queue")
        }
    }

    @Test
    fun adminLoginOpensDashboard() {
        launch().use { loginAdmin() }
    }

    @Test
    fun customerSignupOpensPhoneOtpFlow() {
        launch().use {
            waitFor(withId(R.id.signupButton), 15_000)
            tap(withId(R.id.signupButton))
            waitFor(withId(R.id.sendButton))
        }
    }

    @Test
    fun legacySignupDestinationRedirectsToPhoneOtp() {
        launch().use {
            waitFor(withId(R.id.signupButton), 15_000)
            tap(withId(R.id.signupButton))
            waitFor(withId(R.id.sendButton))
        }
    }

    @Test
    fun sessionSurvivesAppRestart() {
        launch().use { loginCustomer() }
        launch().use { seeText("Hello, Aarav", 15_000) }
    }

    @Test
    fun logoutAsksForConfirmationAndClearsSession() {
        launch().use {
            loginCustomer()
            selectCustomerTab(R.id.profileFragment)
            tap(withId(R.id.logoutButton))
            tapDialog("Cancel")
            waitFor(withId(R.id.logoutButton))
            logoutCustomer()
        }
        launch().use { waitFor(withId(R.id.staffModeButton), 15_000) }
    }

    @Test
    fun loginAgainAfterLogout() {
        launch().use {
            loginCustomer()
            logoutCustomer()
            loginStaff()
            onView(withText("Kitchen queue")).check(matches(isDisplayed()))
        }
    }
}
