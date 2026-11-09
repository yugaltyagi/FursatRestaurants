package com.example.fursatrestaurants

import com.example.fursatrestaurants.data.local.SampleData
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.Validators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingTest {
    @Test
    fun taxAndDeliveryAreAdded() {
        assertEquals(20.0, Pricing.tax(400.0), 0.001)
        assertEquals(30.0, Pricing.delivery(400.0), 0.001)
        assertEquals(450.0, Pricing.total(400.0), 0.001)
    }

    @Test
    fun emptyCartHasNoDeliveryFee() {
        assertEquals(0.0, Pricing.delivery(0.0), 0.001)
        assertEquals(0.0, Pricing.total(0.0), 0.001)
    }

    @Test
    fun sampleOrdersMatchPricing() {
        SampleData.sampleOrders(now = 1_700_000_000_000L).forEach { order ->
            val subtotal = Pricing.round2(order.items.sumOf { it.lineTotal })
            assertEquals(subtotal, order.subtotal, 0.001)
            assertEquals(Pricing.tax(subtotal), order.tax, 0.001)
            assertEquals(Pricing.total(subtotal), order.total, 0.001)
        }
    }

    @Test
    fun phoneAndEmailValidation() {
        assertEquals("9876543210", Validators.normalizePhone("+91 98765 43210"))
        assertTrue(Validators.isEmail("customer@fursat.com"))
        assertFalse(Validators.isEmail("not-an-email"))
        assertTrue(Validators.isPhone("09876543210"))
        assertFalse(Validators.isPhone("1234567890"))
        assertFalse(Validators.isPhone("98765"))
        assertEquals("+919876543210", Validators.toE164("098765 43210"))
        assertFalse(Validators.isPassword("12345"))
    }

    @Test
    fun otpValidation() {
        assertTrue(Validators.isOtp("123456"))
        assertFalse(Validators.isOtp("12345"))
        assertFalse(Validators.isOtp("1234567"))
        assertFalse(Validators.isOtp("12a456"))
        assertFalse(Validators.isOtp(""))
    }
}
