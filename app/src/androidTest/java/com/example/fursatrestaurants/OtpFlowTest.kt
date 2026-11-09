package com.example.fursatrestaurants

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withSubstring
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.example.fursatrestaurants.TestUi.launch
import com.example.fursatrestaurants.TestUi.logoutCustomer
import com.example.fursatrestaurants.TestUi.seeText
import com.example.fursatrestaurants.TestUi.tap
import com.example.fursatrestaurants.TestUi.type
import com.example.fursatrestaurants.TestUi.waitFor
import org.hamcrest.Matchers.not
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class OtpFlowTest {

    private fun openOtp() {
        waitFor(withId(R.id.otpButton), 15_000)
        tap(withId(R.id.otpButton))
        waitFor(withId(R.id.sendButton))
    }

    private fun sendCode(phone: String) {
        type(R.id.phoneInput, phone)
        tap(withId(R.id.sendButton))
        waitFor(withId(R.id.codeInput))
    }

    private fun enterCode(code: String) {
        type(R.id.codeInput, code)
        tap(withId(R.id.verifyButton))
    }

    @Test
    fun invalidPhoneIsRejectedBeforeSending() {
        launch().use {
            openOtp()
            tap(withId(R.id.sendButton))
            seeText("Enter a valid 10-digit mobile number")
            type(R.id.phoneInput, "12345")
            tap(withId(R.id.sendButton))
            seeText("Enter a valid 10-digit mobile number")
            type(R.id.phoneInput, "1234567890")
            tap(withId(R.id.sendButton))
            seeText("Enter a valid 10-digit mobile number")
            onView(withId(R.id.sendButton)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun sendOtpShowsCodeStepWithMaskedNumber() {
        launch().use {
            openOtp()
            sendCode("9876543210")
            seeText("Code sent to +91 98765 43210")
        }
    }

    @Test
    fun malformedAndWrongCodesAreRejected() {
        launch().use {
            openOtp()
            sendCode("9876543210")
            enterCode("123")
            seeText("Enter the 6-digit code")
            enterCode("111111")
            seeText("Incorrect code. Check the SMS and try again.")
            onView(withId(R.id.codeInput)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun existingCustomerSignsInWithOtp() {
        launch().use {
            openOtp()
            sendCode("9876543210")
            enterCode("123456")
            seeText("Hello, Aarav")
        }
    }

    @Test
    fun staffCannotSignInWithCustomerOtp() {
        launch().use {
            openOtp()
            sendCode("9876543211")
            enterCode("123456")
            seeText("Staff and admins must sign in with email and password")
        }
    }

    @Test
    fun adminCannotSignInWithCustomerOtp() {
        launch().use {
            openOtp()
            sendCode("9876543212")
            enterCode("123456")
            seeText("Staff and admins must sign in with email and password")
        }
    }

    @Test
    fun newPhoneCreatesAccountThenSignsInDirectly() {
        launch().use {
            openOtp()
            sendCode("9123456789")
            enterCode("123456")
            seeText("Almost done")
            tap(withId(R.id.continueButton))
            seeText("Enter your name")
            type(R.id.nameInput, "Neha Kapoor")
            tap(withId(R.id.continueButton))
            seeText("Hello, Neha")
            logoutCustomer()
            openOtp()
            sendCode("9123456789")
            enterCode("123456")
            seeText("Hello, Neha")
        }
    }

    @Test
    fun resendIsLockedDuringCooldownThenWorks() {
        launch().use {
            openOtp()
            sendCode("9876543210")
            waitFor(withSubstring("Resend code in"))
            onView(withId(R.id.resendButton)).check(matches(not(isEnabled())))
            waitFor(withId(R.id.resendButton), 2_000)
            waitFor(withText("Resend code"), 40_000)
            onView(withId(R.id.resendButton)).check(matches(isEnabled()))
            tap(withId(R.id.resendButton))
            waitFor(withSubstring("Resend code in"))
            enterCode("123456")
            seeText("Hello, Aarav")
        }
    }

    @Test
    fun changingToStaffPhoneDoesNotGrantStaffAccess() {
        launch().use {
            openOtp()
            sendCode("9876543210")
            tap(withId(R.id.changeButton))
            waitFor(withId(R.id.sendButton))
            sendCode("9876543211")
            seeText("Code sent to +91 98765 43211")
            enterCode("123456")
            seeText("Staff and admins must sign in with email and password")
        }
    }

    @Test
    fun otpSessionSurvivesRestart() {
        launch().use {
            openOtp()
            sendCode("9876543210")
            enterCode("123456")
            seeText("Hello, Aarav")
        }
        launch().use { seeText("Hello, Aarav", 15_000) }
    }

    @Test
    fun otpScreenSurvivesRotationMidFlow() {
        launch().use { scenario ->
            openOtp()
            sendCode("9876543210")
            scenario.recreate()
            waitFor(withId(R.id.codeInput))
            enterCode("123456")
            seeText("Hello, Aarav")
        }
    }
}
