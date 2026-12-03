package com.example.fursatrestaurants

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.fursatrestaurants.data.local.DemoAccounts
import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.data.repo.AuthRepository
import com.example.fursatrestaurants.data.repo.CartRepository
import com.example.fursatrestaurants.data.repo.OtpEvent
import com.example.fursatrestaurants.data.repo.PhoneSignIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Repository behaviour that is hard to reach through the UI: expiry, reuse, storage, and role checks. */
@RunWith(AndroidJUnit4::class)
class RepositoryRulesTest {
    private val app: FursatApp = ApplicationProvider.getApplicationContext()
    private val container get() = app.container

    private fun otpRepo(clock: () -> Long): AuthRepository =
        AuthRepository(LocalStore(app), CoroutineScope(SupervisorJob() + Dispatchers.Default), clock)

    private fun requestCode(repo: AuthRepository, phone: String) = runBlocking {
        TestUi.launch().use { scenario ->
            scenario.onActivity { activity -> repo.requestOtp(activity, phone, resend = false) }
            val event = withTimeout(5_000) { repo.otpEvents.first() }
            assertTrue("Expected CodeSent but was $event", event is OtpEvent.CodeSent)
        }
    }

    private suspend fun loginCustomer(repo: AuthRepository = container.auth, phone: String = DemoAccounts.CUSTOMER_PHONE) {
        requestCode(repo, phone)
        when (val result = repo.verifyOtp(DemoAccounts.DEMO_OTP).getOrThrow()) {
            is PhoneSignIn.Existing -> Unit
            is PhoneSignIn.NewUser -> repo.completePhoneProfile(
                "Test Customer",
                "",
                DeliveryAddress(
                    id = "test-home",
                    label = "Home",
                    recipientName = "Test Customer",
                    phone = phone,
                    streetAddress = "12 MG Road",
                    area = "Vijay Nagar",
                    city = "Indore",
                    state = "Madhya Pradesh",
                    isDefault = true,
                ),
                "01/01/1990",
            ).getOrThrow()
        }
    }

    @Test
    fun expiredOtpIsRejected() = runBlocking {
        var now = 1_000_000L
        val repo = otpRepo { now }
        requestCode(repo, DemoAccounts.CUSTOMER_PHONE)
        now += AuthRepository.OTP_VALID_MS + 1
        val result = repo.verifyOtp(DemoAccounts.DEMO_OTP)
        assertTrue(result.isFailure)
        assertEquals("This code has expired. Request a new one.", result.exceptionOrNull()?.message)
    }

    @Test
    fun otpCannotBeReused() = runBlocking {
        val repo = otpRepo { System.currentTimeMillis() }
        requestCode(repo, DemoAccounts.CUSTOMER_PHONE)
        val first = repo.verifyOtp(DemoAccounts.DEMO_OTP)
        assertTrue((first.getOrNull() as? PhoneSignIn.Existing)?.user?.id == DemoAccounts.CUSTOMER_ID)
        val second = repo.verifyOtp(DemoAccounts.DEMO_OTP)
        assertTrue(second.isFailure)
    }

    @Test
    fun verifyWithoutRequestingFails() = runBlocking {
        val repo = otpRepo { System.currentTimeMillis() }
        assertTrue(repo.verifyOtp("123456").isFailure)
    }

    @Test
    fun otpIsNeverWrittenToStorage() {
        val repo = otpRepo { System.currentTimeMillis() }
        requestCode(repo, DemoAccounts.CUSTOMER_PHONE)
        val prefs = app.getSharedPreferences("fursat_store", Context.MODE_PRIVATE).all
        prefs.forEach { (key, value) ->
            assertFalse("OTP data found under $key", key.contains("otp", true) || key.contains("verification", true))
            assertFalse("OTP code found under $key", value.toString().contains(DemoAccounts.DEMO_OTP))
        }
    }

    @Test
    fun customerCannotUseAdminOrKitchenActions() = runBlocking {
        loginCustomer()
        assertEquals(UserRole.CUSTOMER, container.auth.current()?.role)
        val food = container.menu.foods.value.first()
        assertTrue(container.menu.saveFood(food.copy(price = 1.0)).isFailure)
        assertTrue(container.menu.deleteFood(food.id).isFailure)
        assertTrue(container.menu.saveCategory(Category("x", "Hack")).isFailure)
        assertTrue(container.menu.publishSample().isFailure)
        assertTrue(container.orders.updateStatus("FR9P3L7A", OrderStatus.DELIVERED).isFailure)
        assertTrue(container.auth.setRole(DemoAccounts.CUSTOMER_ID, UserRole.ADMIN).isFailure)
        assertTrue(container.auth.addStaff("X Y", "x@y.com", "9000000002", "secret12").isFailure)
        assertEquals(food.price, container.menu.food(food.id)?.price)
    }

    @Test
    fun staffCannotManageMenuButCanUpdateStatus() = runBlocking {
        container.auth.login(DemoAccounts.STAFF_EMAIL, DemoAccounts.STAFF_PASSWORD).getOrThrow()
        val food = container.menu.foods.value.first()
        assertTrue(container.menu.saveFood(food.copy(price = 1.0)).isFailure)
        assertTrue(container.auth.setRole(DemoAccounts.CUSTOMER_ID, UserRole.STAFF).isFailure)
        assertTrue(container.orders.updateStatus("FR9P3L7A", OrderStatus.READY).isSuccess)
        assertEquals(OrderStatus.READY, container.orders.order("FR9P3L7A")?.status)
    }

    @Test
    fun customerCannotRateSomeoneElsesOrUndeliveredOrder() = runBlocking {
        loginCustomer()
        val undelivered = container.orders.submitFeedback("FR9P3L7A", 5, "")
        assertEquals("You can rate an order after it is delivered", undelivered.exceptionOrNull()?.message)
        assertTrue(container.orders.submitFeedback("FR4K8M2Q", 0, "").isFailure)
        assertTrue(container.orders.submitFeedback("FR4K8M2Q", 6, "").isFailure)
        assertTrue(container.orders.submitFeedback("FR4K8M2Q", 4, "Nice").isSuccess)
    }

    /** The cart switches owner on the main thread after a sign-in; wait for that before adding. */
    private suspend fun awaitCartOwner(userId: String) {
        withTimeout(3_000) {
            while (LocalStore(app).cartOwner() != userId) delay(50)
        }
    }

    @Test
    fun cartRejectsInvalidQuantitiesAndUnavailableFood() = runBlocking {
        loginCustomer()
        awaitCartOwner(DemoAccounts.CUSTOMER_ID)
        val cart = container.cart
        val food = container.menu.foods.value.first()
        assertFalse(cart.add(food, 0, emptyList()))
        assertFalse(cart.add(food, -3, emptyList()))
        assertFalse(cart.add(food.copy(isAvailable = false), 1, emptyList()))
        assertTrue(cart.add(food, 50, emptyList()))
        assertEquals(CartRepository.MAX_QUANTITY, cart.currentItems().single().quantity)
        val key = cart.currentItems().single().key
        cart.setQuantity(key, 0)
        cart.setQuantity(key, 999)
        assertEquals(CartRepository.MAX_QUANTITY, cart.currentItems().single().quantity)
    }

    @Test
    fun emptyCartCannotBeOrdered() = runBlocking {
        loginCustomer()
        container.cart.clear()
        val result = container.orders.place("Aarav Mehta", "9876543210", "221, Lake Road, Bhopal")
        assertEquals("Your cart is empty", result.exceptionOrNull()?.message)
    }

    @Test
    fun cartBelongsToTheSignedInCustomer() = runBlocking {
        loginCustomer()
        awaitCartOwner(DemoAccounts.CUSTOMER_ID)
        container.cart.add(container.menu.foods.value.first(), 2, emptyList())
        assertEquals(1, container.cart.currentItems().size)
        container.auth.logout()
        loginCustomer(phone = "9000000003")
        val otherId = container.auth.current()?.id ?: error("Customer profile not created")
        awaitCartOwner(otherId)
        assertTrue(container.cart.currentItems().isEmpty())
        container.auth.logout()
        loginCustomer()
        awaitCartOwner(DemoAccounts.CUSTOMER_ID)
        assertTrue(container.cart.currentItems().isEmpty())
    }
}
