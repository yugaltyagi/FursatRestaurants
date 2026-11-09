package com.example.fursatrestaurants

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.hasSibling
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import com.example.fursatrestaurants.TestUi.launch
import com.example.fursatrestaurants.TestUi.loginAdmin
import com.example.fursatrestaurants.TestUi.loginCustomer
import com.example.fursatrestaurants.TestUi.loginWithPassword
import com.example.fursatrestaurants.TestUi.logoutFromToolbar
import com.example.fursatrestaurants.TestUi.seeText
import com.example.fursatrestaurants.TestUi.tap
import com.example.fursatrestaurants.TestUi.tapDialog
import com.example.fursatrestaurants.TestUi.type
import com.example.fursatrestaurants.TestUi.waitFor
import com.example.fursatrestaurants.TestUi.waitGone
import com.example.fursatrestaurants.TestUi.waitPresent
import org.hamcrest.Matchers.allOf
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class AdminFlowTest {

    private fun count(id: Int, value: String) = waitPresent(allOf(withId(id), withText(value)))

    /** Taps the positive button of the visible dialog, which avoids clashing with a same-named title. */
    private fun confirmDialog() {
        waitFor(withId(android.R.id.button1))
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click())
    }

    private fun adminFoodRow(name: String) = allOf(withId(R.id.foodName), withText(name))

    @Test
    fun dashboardShowsLiveCounts() {
        launch().use {
            loginAdmin()
            seeText("Hello, Fursat")
            count(R.id.countFood, "13")
            count(R.id.countCategories, "5")
            count(R.id.countOrders, "3")
            count(R.id.countCustomers, "1")
            count(R.id.countStaff, "1")
            count(R.id.countPayments, "3")
            count(R.id.countFeedback, "1")
        }
    }

    @Test
    fun foodCanBeAddedEditedAndDeleted() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tileFood))
            tap(withId(R.id.primaryButton))
            tap(withId(R.id.saveButton))
            seeText("Enter your name")
            seeText("Enter a valid price")
            type(R.id.nameInput, "Masala Dosa")
            type(R.id.descriptionInput, "Crisp rice crepe with spiced potato.")
            type(R.id.priceInput, "0")
            tap(withId(R.id.saveButton))
            seeText("Enter a valid price")
            type(R.id.priceInput, "149")
            tap(withId(R.id.saveButton))

            waitFor(adminFoodRow("Masala Dosa"))
            waitFor(allOf(withId(R.id.foodMeta), withText("₹149"), hasSibling(adminFoodRow("Masala Dosa"))))
            tap(adminFoodRow("Masala Dosa"))
            waitFor(allOf(withId(R.id.priceInput), withText("149")))
            waitPresent(allOf(withId(R.id.categoryInput), withText("Starters")))
            type(R.id.priceInput, "159")
            tap(withId(R.id.saveButton))
            waitFor(allOf(withId(R.id.foodMeta), withText("₹159"), hasSibling(adminFoodRow("Masala Dosa"))))

            tap(adminFoodRow("Masala Dosa"))
            tap(withId(R.id.deleteButton))
            seeText("Masala Dosa will be removed from the menu.")
            tapDialog("Delete")
            waitGone(adminFoodRow("Masala Dosa"))
            pressBack()
            count(R.id.countFood, "13")
        }
    }

    @Test
    fun hiddenFoodDisappearsFromCustomerMenu() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tileFood))
            tap(adminFoodRow("Paneer Tikka"))
            tap(withId(R.id.availableSwitch))
            tap(withId(R.id.saveButton))
            waitFor(allOf(withId(R.id.foodMeta), withText("₹249 · Hidden")))
            pressBack()
            logoutFromToolbar()

            loginCustomer()
            seeText("Hello, Aarav")
            waitFor(withText("Chicken 65"))
            waitGone(withText("Paneer Tikka"))
        }
    }

    @Test
    fun publishSampleMenuRestoresDeletedDish() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tileFood))
            tap(adminFoodRow("Paneer Tikka"))
            tap(withId(R.id.deleteButton))
            tapDialog("Delete")
            waitGone(adminFoodRow("Paneer Tikka"))
            tap(withId(R.id.secondaryButton))
            seeText("Replace the current menu with the sample dishes?")
            confirmDialog()
            seeText("Sample menu published")
            waitFor(adminFoodRow("Paneer Tikka"))
        }
    }

    @Test
    fun categoriesCanBeAddedRenamedAndDeleted() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tileCategories))
            waitFor(allOf(withId(R.id.name), withText("Starters")))
            tap(withId(R.id.addButton))
            seeText("This field is required")

            type(R.id.nameInput, "Soups")
            tap(withId(R.id.addButton))
            waitFor(allOf(withId(R.id.name), withText("Soups")))

            type(R.id.nameInput, "starters")
            tap(withId(R.id.addButton))
            seeText("That category already exists")

            tap(allOf(withId(R.id.name), withText("Soups")))
            waitFor(withText("Rename category"))
            type(R.id.renameInput, "Soup Bowls")
            confirmDialog()
            seeText("Category renamed")
            waitFor(allOf(withId(R.id.name), withText("Soup Bowls")))

            tap(allOf(withId(R.id.deleteButton), hasSibling(withText("Soup Bowls"))))
            tapDialog("Delete")
            waitGone(allOf(withId(R.id.name), withText("Soup Bowls")))

            tap(allOf(withId(R.id.deleteButton), hasSibling(withText("Mains"))))
            tapDialog("Delete")
            seeText("Move or delete the dishes in this category first.")
            waitFor(allOf(withId(R.id.name), withText("Mains")))
        }
    }

    @Test
    fun adminChangesOrderStatus() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tileOrders))
            tap(allOf(withId(R.id.orderId), withText("FR9P3L7A")))
            waitFor(withText("FR9P3L7A")).inRoot(isDialog())
            tapDialog("Ready")
            confirmDialog()
            seeText("Status updated")
            waitFor(allOf(withId(R.id.status), withText("Ready"), hasSibling(allOf(withId(R.id.orderId), withText("FR9P3L7A")))))
        }
    }

    @Test
    fun customersAndStaffCanBeManaged() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tileCustomers))
            waitFor(allOf(withId(R.id.name), withText("Aarav Mehta")))
            waitFor(withText("customer@fursat.com · 9876543210"))
            pressBack()

            tap(withId(R.id.tileStaff))
            waitFor(allOf(withId(R.id.name), withText("Kitchen Team")))
            tap(withId(R.id.primaryButton))
            waitFor(withText("Add staff")).inRoot(isDialog())
            type(R.id.nameInput, "Ravi Cook")
            type(R.id.emailInput, "ravi@fursat.com")
            type(R.id.phoneInput, "9123456780")
            type(R.id.passwordInput, "ravi1234")
            confirmDialog()
            seeText("Staff access updated")
            waitFor(allOf(withId(R.id.name), withText("Ravi Cook")))

            tap(allOf(withId(R.id.roleButton), hasSibling(withText("Ravi Cook"))))
            confirmDialog()
            seeText("Role updated")
            waitGone(allOf(withId(R.id.name), withText("Ravi Cook")))
            pressBack()
            count(R.id.countCustomers, "2")
            count(R.id.countStaff, "1")

            tap(withId(R.id.tileCustomers))
            tap(allOf(withId(R.id.roleButton), hasSibling(withText("Ravi Cook"))))
            confirmDialog()
            seeText("Role updated")
            pressBack()
            count(R.id.countStaff, "2")
            logoutFromToolbar()

            loginWithPassword("ravi@fursat.com", "ravi1234")
            waitFor(withId(R.id.orderList))
        }
    }

    @Test
    fun paymentsAndFeedbackAreListed() {
        launch().use {
            loginAdmin()
            tap(withId(R.id.tilePayments))
            waitFor(allOf(withId(R.id.orderId), withText("FR9P3L7A")))
            waitFor(withText("Pay on delivery · Preparing"))
            waitFor(withText("₹495.15"))
            pressBack()

            tap(withId(R.id.tileFeedback))
            waitFor(withText("Dal was rich and the rotis were still warm."))
            waitFor(withText("★★★★★"))
        }
    }

    @Test
    fun adminLogsOut() {
        launch().use {
            loginAdmin()
            logoutFromToolbar()
            onView(withId(R.id.identifierInput)).check(matches(isDisplayed()))
        }
    }
}
