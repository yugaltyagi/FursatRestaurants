package com.example.fursatrestaurants

import androidx.lifecycle.Lifecycle
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.Espresso.pressBackUnconditionally
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.example.fursatrestaurants.TestUi.launch
import com.example.fursatrestaurants.TestUi.loginCustomer
import com.example.fursatrestaurants.TestUi.logoutCustomer
import com.example.fursatrestaurants.TestUi.seeText
import com.example.fursatrestaurants.TestUi.setRating
import com.example.fursatrestaurants.TestUi.tap
import com.example.fursatrestaurants.TestUi.tapDialog
import com.example.fursatrestaurants.TestUi.type
import com.example.fursatrestaurants.TestUi.waitFor
import com.example.fursatrestaurants.TestUi.waitGone
import com.example.fursatrestaurants.TestUi.waitPresent
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class CustomerFlowTest {

    private fun search(text: String) {
        type(R.id.searchInput, text)
    }

    private fun addFromHome(dish: String) {
        search(dish)
        waitFor(allOf(withId(R.id.foodName), withText(dish)))
        tap(withId(R.id.addButton))
        seeText("Added to cart")
    }

    @Test
    fun homeShowsMenuCardsWithDetails() {
        launch().use {
            loginCustomer()
            waitFor(allOf(withId(R.id.foodName), withText("Paneer Tikka")))
            waitFor(allOf(withId(R.id.foodPrice), withText("₹249")))
            waitFor(allOf(withId(R.id.foodName), withText("Butter Chicken")))
        }
    }

    @Test
    fun categoryChipsFilterTheMenu() {
        launch().use {
            loginCustomer()
            tap(allOf(withId(R.id.categoryName), withText("Desserts")))
            waitFor(withText("Gulab Jamun"))
            waitGone(withText("Paneer Tikka"))
            tap(allOf(withId(R.id.categoryName), withText("All")))
            waitFor(withText("Paneer Tikka"))
        }
    }

    @Test
    fun searchFiltersAndShowsNoResultsState() {
        launch().use {
            loginCustomer()
            search("lassi")
            waitFor(withText("Mango Lassi"))
            waitGone(withText("Paneer Tikka"))
            search("pizza")
            seeText("No dishes match your search")
            search("")
            waitFor(withText("Paneer Tikka"))
        }
    }

    @Test
    fun fullOrderFlowFromMenuToTracking() {
        launch().use {
            loginCustomer()
            search("Butter Chicken")
            tap(allOf(withId(R.id.foodName), withText("Butter Chicken")))

            waitFor(allOf(withId(R.id.foodName), withText("Butter Chicken")))
            waitFor(allOf(withId(R.id.quantityValue), withText("1")))
            waitPresent(allOf(withId(R.id.linePrice), withText("₹349")))
            tap(withId(R.id.increaseButton))
            waitFor(allOf(withId(R.id.quantityValue), withText("2")))
            tap(withText("Extra butter"))
            waitPresent(allOf(withId(R.id.linePrice), withText("₹758")))
            tap(withId(R.id.addToCartButton))
            seeText("Added to cart")
            tap(withId(R.id.backButton))

            tap(withId(R.id.cartFragment))
            waitFor(allOf(withId(R.id.itemName), withText("Butter Chicken")))
            waitFor(allOf(withId(R.id.itemAddons), withText("Extra butter")))
            waitFor(allOf(withId(R.id.quantityValue), withText("2")))
            tap(withId(R.id.increaseButton))
            waitFor(allOf(withId(R.id.quantityValue), withText("3")))
            tap(withId(R.id.decreaseButton))
            waitFor(allOf(withId(R.id.quantityValue), withText("2")))
            waitPresent(allOf(withId(R.id.subtotalValue), withText("₹758")))
            waitPresent(allOf(withId(R.id.taxValue), withText("₹37.90")))
            waitPresent(allOf(withId(R.id.deliveryValue), withText("₹30")))
            waitPresent(allOf(withId(R.id.totalValue), withText("₹825.90")))
            tap(withId(R.id.checkoutButton))

            waitFor(allOf(withId(R.id.nameInput), withText("Aarav Mehta")))
            waitPresent(allOf(withId(R.id.summaryText), withText("2 × Butter Chicken (Extra butter)")))
            waitPresent(allOf(withId(R.id.placeOrderButton), withText("Place order · ₹825.90")))
            tap(withId(R.id.placeOrderButton))

            waitFor(withText("Order placed"))
            waitPresent(allOf(withId(R.id.status), withText("Received")))
            waitPresent(allOf(withId(R.id.summary), withText("2 × Butter Chicken")))
            waitPresent(allOf(withId(R.id.total), withText("₹825.90")))
            tap(withId(R.id.trackButton))

            waitFor(allOf(withId(R.id.status), withText("Received")))
            waitPresent(withText("Out for delivery"))
            onView(withId(R.id.rateButton)).check(matches(not(isDisplayed())))
            pressBack()
            pressBack()

            seeText("Hello, Aarav")
            tap(withId(R.id.ordersFragment))
            waitFor(withText("Current"))
            waitFor(allOf(withId(R.id.items), withText("2 × Butter Chicken")))
            tap(withId(R.id.cartFragment))
            seeText("Your cart is empty")
        }
    }

    @Test
    fun emptyCartStateAndBrowseButton() {
        launch().use {
            loginCustomer()
            tap(withId(R.id.cartFragment))
            seeText("Your cart is empty")
            onView(withId(R.id.checkoutButton)).check(matches(not(isDisplayed())))
            tap(withId(R.id.browseButton))
            seeText("Hello, Aarav")
        }
    }

    @Test
    fun removingAnItemNeedsConfirmation() {
        launch().use {
            loginCustomer()
            addFromHome("Masala Chai")
            tap(withId(R.id.cartFragment))
            waitFor(allOf(withId(R.id.itemName), withText("Masala Chai")))
            tap(withId(R.id.removeButton))
            seeText("Remove Masala Chai from your cart?")
            tapDialog("Cancel")
            waitFor(allOf(withId(R.id.itemName), withText("Masala Chai")))
            tap(withId(R.id.removeButton))
            tapDialog("Remove")
            seeText("Your cart is empty")
        }
    }

    @Test
    fun quantityCannotDropBelowOneOrExceedTwenty() {
        launch().use {
            loginCustomer()
            search("Masala Chai")
            tap(allOf(withId(R.id.foodName), withText("Masala Chai")))
            waitFor(allOf(withId(R.id.quantityValue), withText("1")))
            onView(withId(R.id.decreaseButton)).check(matches(not(isEnabled())))
            tap(withId(R.id.increaseButton))
            repeat(24) { onView(withId(R.id.increaseButton)).perform(click()) }
            waitFor(allOf(withId(R.id.quantityValue), withText("20")))
            onView(withId(R.id.increaseButton)).check(matches(not(isEnabled())))
        }
    }

    @Test
    fun checkoutValidatesDeliveryDetails() {
        launch().use {
            loginCustomer()
            addFromHome("Masala Chai")
            tap(withId(R.id.cartFragment))
            tap(withId(R.id.checkoutButton))
            type(R.id.nameInput, "")
            type(R.id.phoneInput, "12345")
            type(R.id.addressInput, "short")
            tap(withId(R.id.placeOrderButton))
            seeText("Enter your name")
            seeText("Enter a 10-digit phone number")
            seeText("Enter a delivery address")
            waitFor(withId(R.id.placeOrderButton))
        }
    }

    @Test
    fun deliveredOrderCanBeRatedPrivatelyOnce() {
        launch().use {
            loginCustomer()
            tap(withId(R.id.ordersFragment))
            waitFor(withText("Previous orders"))
            tap(withText("FR4K8M2Q"))
            waitFor(allOf(withId(R.id.status), withText("Delivered")))
            tap(withId(R.id.rateButton))
            tap(withId(R.id.submitButton))
            seeText("Choose a star rating")
            waitFor(withId(R.id.ratingBar)).perform(setRating(4f))
            type(R.id.reviewInput, "Great naan")
            tap(withId(R.id.submitButton))
            waitFor(allOf(withId(R.id.ratedNote), withText("4 ★  Great naan")))
            onView(withId(R.id.rateButton)).check(matches(not(isDisplayed())))
        }
    }

    @Test
    fun undeliveredOrderCannotBeRated() {
        launch().use {
            loginCustomer()
            tap(withId(R.id.ordersFragment))
            tap(withText("FR9P3L7A"))
            waitFor(allOf(withId(R.id.status), withText("Preparing")))
            onView(withId(R.id.rateButton)).check(matches(not(isDisplayed())))
        }
    }

    @Test
    fun ordersScreenSeparatesCurrentAndPrevious() {
        launch().use {
            loginCustomer()
            tap(withId(R.id.ordersFragment))
            waitFor(withText("Current"))
            waitFor(withText("Previous orders"))
            waitFor(withText("FR9P3L7A"))
            waitFor(withText("FR4K8M2Q"))
            waitPresent(withText("FR1D8N4C"))
        }
    }

    @Test
    fun profileShowsDetailsAndSavesChanges() {
        launch().use {
            loginCustomer()
            tap(withId(R.id.profileFragment))
            waitFor(allOf(withId(R.id.displayName), withText("Aarav Mehta")))
            waitFor(allOf(withId(R.id.displayEmail), withText("customer@fursat.com")))
            type(R.id.phoneInput, "123")
            tap(withId(R.id.saveButton))
            seeText("Enter a 10-digit phone number")
            type(R.id.phoneInput, "9876543210")
            type(R.id.addressInput, "12, MG Road, Indore")
            tap(withId(R.id.saveButton))
            seeText("Saved")
            tap(withId(R.id.ordersCard))
            waitFor(withText("FR9P3L7A"))
        }
    }

    @Test
    fun savedAddressPrefillsCheckout() {
        launch().use {
            loginCustomer()
            tap(withId(R.id.profileFragment))
            type(R.id.addressInput, "12, MG Road, Indore")
            tap(withId(R.id.saveButton))
            seeText("Saved")
            tap(withId(R.id.homeFragment))
            addFromHome("Masala Chai")
            tap(withId(R.id.cartFragment))
            tap(withId(R.id.checkoutButton))
            waitFor(allOf(withId(R.id.addressInput), withText("12, MG Road, Indore")))
        }
    }

    @Test
    fun backNavigationReturnsThroughScreens() {
        launch().use { scenario ->
            loginCustomer()
            tap(allOf(withId(R.id.foodName), withText("Paneer Tikka")))
            waitFor(withId(R.id.addToCartButton))
            pressBack()
            seeText("Hello, Aarav")
            tap(withId(R.id.cartFragment))
            seeText("Your cart is empty")
            pressBack()
            seeText("Hello, Aarav")
            tap(withId(R.id.ordersFragment))
            tap(withText("FR9P3L7A"))
            waitFor(withId(R.id.steps))
            tap(allOf(isDescendantOfA(withId(R.id.toolbar)), withContentDescription("Back")))
            waitFor(withText("Current"))
            pressBack()
            seeText("Hello, Aarav")
            pressBackUnconditionally()
            Thread.sleep(800)
            assertEquals(Lifecycle.State.DESTROYED, scenario.state)
        }
    }

    @Test
    fun cartSurvivesAppRestart() {
        launch().use {
            loginCustomer()
            addFromHome("Mango Lassi")
        }
        launch().use {
            seeText("Hello, Aarav", 15_000)
            tap(withId(R.id.cartFragment))
            waitFor(allOf(withId(R.id.itemName), withText("Mango Lassi")))
        }
    }

    @Test
    fun checkoutSurvivesRotation() {
        launch().use { scenario ->
            loginCustomer()
            addFromHome("Mango Lassi")
            tap(withId(R.id.cartFragment))
            tap(withId(R.id.checkoutButton))
            type(R.id.addressInput, "45, Park Street, Kolkata")
            scenario.recreate()
            waitFor(allOf(withId(R.id.addressInput), withText("45, Park Street, Kolkata")))
            tap(withId(R.id.placeOrderButton))
            waitFor(withText("Order placed"))
        }
    }

    @Test
    fun logoutFromProfile() {
        launch().use {
            loginCustomer()
            logoutCustomer()
            waitGone(withId(R.id.bottomNav))
        }
    }
}
