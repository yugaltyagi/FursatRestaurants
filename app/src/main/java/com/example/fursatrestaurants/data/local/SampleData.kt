package com.example.fursatrestaurants.data.local

import com.example.fursatrestaurants.data.model.Addon
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.Order
import com.example.fursatrestaurants.data.model.OrderLine
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.UserProfile
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.util.Pricing

object DemoAccounts {
    const val CUSTOMER_ID = "user_customer"
    const val STAFF_ID = "user_staff"
    const val ADMIN_ID = "user_admin"
    const val CUSTOMER_EMAIL = "customer@fursat.com"
    const val STAFF_EMAIL = "staff@fursat.com"
    const val ADMIN_EMAIL = "admin@fursat.com"
    const val STAFF_PASSWORD = "staff123"
    const val ADMIN_PASSWORD = "admin123"
    const val CUSTOMER_PHONE = "9876543210"
    const val STAFF_PHONE = "9876543211"
    const val ADMIN_PHONE = "9876543212"
    const val CUSTOMER_NAME = "Aarav Mehta"
    const val ADDRESS = "221, Lake Road, Bhopal"

    /** Sample-data mode only. Firebase mode always uses the SMS code from Firebase. */
    const val DEMO_OTP = "123456"
}

object SampleData {
    val categories = listOf(
        Category("cat_starters", "Starters"),
        Category("cat_mains", "Mains"),
        Category("cat_breads", "Breads"),
        Category("cat_desserts", "Desserts"),
        Category("cat_drinks", "Drinks"),
    )

    val foods = listOf(
        food(
            id = "food_paneer_tikka",
            name = "Paneer Tikka",
            description = "Charred cottage cheese, peppers, and a mint yoghurt marinade.",
            price = 249.0,
            rating = 4.6,
            ratingCount = 186,
            categoryId = "cat_starters",
            image = "photo-1567188040759-fb8a883dc6d8",
            addons = listOf(
                Addon("tikka_paneer", "Extra paneer", 50.0),
                Addon("tikka_mint", "Mint chutney", 20.0),
            ),
        ),
        food(
            id = "food_chicken_65",
            name = "Chicken 65",
            description = "Crisp spiced chicken with curry leaves and a squeeze of lime.",
            price = 279.0,
            rating = 4.5,
            ratingCount = 142,
            categoryId = "cat_starters",
            image = "photo-1599487488170-d11ec9c172f0",
            addons = listOf(Addon("c65_sauce", "Extra spice sauce", 25.0)),
        ),
        food(
            id = "food_spring_rolls",
            name = "Veg Spring Rolls",
            description = "Crisp rolls packed with vegetables, served with sweet chilli.",
            price = 189.0,
            rating = 4.3,
            ratingCount = 96,
            categoryId = "cat_starters",
            image = "photo-1606525437679-037aca74a3e9",
        ),
        food(
            id = "food_butter_chicken",
            name = "Butter Chicken",
            description = "Tandoor chicken in a slow tomato-butter gravy. A house favourite.",
            price = 349.0,
            rating = 4.8,
            ratingCount = 420,
            categoryId = "cat_mains",
            image = "photo-1603894584373-5ac82b2ae398",
            addons = listOf(
                Addon("bc_butter", "Extra butter", 30.0),
                Addon("bc_chicken", "Extra chicken", 70.0),
            ),
        ),
        food(
            id = "food_dal_makhani",
            name = "Dal Makhani",
            description = "Black lentils simmered overnight with butter and cream.",
            price = 229.0,
            rating = 4.7,
            ratingCount = 260,
            categoryId = "cat_mains",
            image = "photo-1546833999-b9f581a1996d",
            addons = listOf(Addon("dal_butter", "Extra butter", 30.0)),
        ),
        food(
            id = "food_biryani",
            name = "Hyderabadi Biryani",
            description = "Fragrant basmati, slow-cooked chicken, and fried onions.",
            price = 329.0,
            rating = 4.6,
            ratingCount = 310,
            categoryId = "cat_mains",
            image = "photo-1563379091339-03b21ab4a4f8",
            addons = listOf(
                Addon("biryani_raita", "Raita", 25.0),
                Addon("biryani_egg", "Boiled egg", 30.0),
            ),
        ),
        food(
            id = "food_paneer_butter",
            name = "Paneer Butter Masala",
            description = "Soft paneer in a silky tomato and cashew gravy.",
            price = 299.0,
            rating = 4.5,
            ratingCount = 198,
            categoryId = "cat_mains",
            image = "photo-1631452180519-c014fe946bc7",
            addons = listOf(Addon("pbm_paneer", "Extra paneer", 50.0)),
        ),
        food(
            id = "food_garlic_naan",
            name = "Garlic Naan",
            description = "Tandoor-baked bread with garlic butter.",
            price = 69.0,
            rating = 4.8,
            ratingCount = 510,
            categoryId = "cat_breads",
            image = "photo-1601050690597-df0568f70950",
            addons = listOf(
                Addon("naan_garlic", "Extra garlic", 15.0),
                Addon("naan_cheese", "Cheese", 30.0),
            ),
        ),
        food(
            id = "food_butter_roti",
            name = "Butter Roti",
            description = "Soft whole-wheat roti finished with butter.",
            price = 39.0,
            rating = 4.4,
            ratingCount = 150,
            categoryId = "cat_breads",
            image = "photo-1626074353765-517a681e40be",
        ),
        food(
            id = "food_gulab_jamun",
            name = "Gulab Jamun",
            description = "Warm milk dumplings soaked in cardamom syrup. Two pieces.",
            price = 99.0,
            rating = 4.7,
            ratingCount = 220,
            categoryId = "cat_desserts",
            image = "photo-1668236543090-82eba5ee5979",
        ),
        food(
            id = "food_brownie",
            name = "Chocolate Brownie",
            description = "A dense chocolate brownie with a crackled top.",
            price = 149.0,
            rating = 4.6,
            ratingCount = 134,
            categoryId = "cat_desserts",
            image = "photo-1606313564200-e75d5e30476c",
            addons = listOf(Addon("brownie_ice", "Vanilla ice cream", 40.0)),
        ),
        food(
            id = "food_lassi",
            name = "Mango Lassi",
            description = "Chilled yoghurt blended with ripe mango.",
            price = 89.0,
            rating = 4.8,
            ratingCount = 176,
            categoryId = "cat_drinks",
            image = "photo-1525385133512-2f3bdd039054",
            addons = listOf(Addon("lassi_mango", "Extra mango", 20.0)),
        ),
        food(
            id = "food_chai",
            name = "Masala Chai",
            description = "Strong tea simmered with ginger, cardamom, and milk.",
            price = 49.0,
            rating = 4.5,
            ratingCount = 340,
            categoryId = "cat_drinks",
            image = "photo-1571934811356-5cc061b6821f",
        ),
    )

    val users = listOf(
        UserProfile(
            id = DemoAccounts.CUSTOMER_ID,
            name = DemoAccounts.CUSTOMER_NAME,
            email = DemoAccounts.CUSTOMER_EMAIL,
            phone = DemoAccounts.CUSTOMER_PHONE,
            address = DemoAccounts.ADDRESS,
            role = UserRole.CUSTOMER,
        ),
        UserProfile(
            id = DemoAccounts.STAFF_ID,
            name = "Kitchen Team",
            email = DemoAccounts.STAFF_EMAIL,
            phone = DemoAccounts.STAFF_PHONE,
            address = "Fursat kitchen",
            role = UserRole.STAFF,
        ),
        UserProfile(
            id = DemoAccounts.ADMIN_ID,
            name = "Fursat Admin",
            email = DemoAccounts.ADMIN_EMAIL,
            phone = DemoAccounts.ADMIN_PHONE,
            address = "Fursat office",
            role = UserRole.ADMIN,
        ),
    )

    val passwords = mapOf(
        DemoAccounts.STAFF_EMAIL to Passwords.hash(DemoAccounts.STAFF_PASSWORD),
        DemoAccounts.ADMIN_EMAIL to Passwords.hash(DemoAccounts.ADMIN_PASSWORD),
    )

    fun sampleOrders(now: Long = System.currentTimeMillis()): List<Order> {
        val byId = foods.associateBy { it.id }
        fun line(id: String, qty: Int, addonIds: List<String> = emptyList()): OrderLine {
            val item = byId.getValue(id)
            val chosen = item.addons.filter { it.id in addonIds }
            val unit = Pricing.round2(item.price + chosen.sumOf { it.price })
            return OrderLine(
                foodId = item.id,
                name = item.name,
                quantity = qty,
                unitPrice = unit,
                addonSummary = chosen.joinToString { it.name },
                lineTotal = Pricing.round2(unit * qty),
            )
        }

        fun order(
            id: String,
            lines: List<OrderLine>,
            status: OrderStatus,
            createdAt: Long,
            rating: Int? = null,
            feedback: String? = null,
        ): Order {
            val subtotal = Pricing.round2(lines.sumOf { it.lineTotal })
            return Order(
                id = id,
                userId = DemoAccounts.CUSTOMER_ID,
                customerName = DemoAccounts.CUSTOMER_NAME,
                phone = DemoAccounts.CUSTOMER_PHONE,
                address = DemoAccounts.ADDRESS,
                items = lines,
                subtotal = subtotal,
                tax = Pricing.tax(subtotal),
                deliveryFee = Pricing.delivery(subtotal),
                total = Pricing.total(subtotal),
                status = status,
                createdAt = createdAt,
                updatedAt = createdAt,
                rating = rating,
                feedback = feedback,
            )
        }

        val hour = 60 * 60 * 1000L
        return listOf(
            order(
                id = "FR4K8M2Q",
                lines = listOf(line("food_butter_chicken", 1), line("food_garlic_naan", 2)),
                status = OrderStatus.DELIVERED,
                createdAt = now - 26 * hour,
            ),
            order(
                id = "FR1D8N4C",
                lines = listOf(line("food_dal_makhani", 1), line("food_butter_roti", 3), line("food_gulab_jamun", 1)),
                status = OrderStatus.DELIVERED,
                createdAt = now - 50 * hour,
                rating = 5,
                feedback = "Dal was rich and the rotis were still warm.",
            ),
            order(
                id = "FR9P3L7A",
                lines = listOf(line("food_biryani", 1, listOf("biryani_raita")), line("food_lassi", 1)),
                status = OrderStatus.PREPARING,
                createdAt = now - 25 * 60 * 1000L,
            ),
        )
    }

    private fun food(
        id: String,
        name: String,
        description: String,
        price: Double,
        rating: Double,
        ratingCount: Int,
        categoryId: String,
        image: String,
        addons: List<Addon> = emptyList(),
    ) = FoodItem(
        id = id,
        name = name,
        description = description,
        price = price,
        rating = rating,
        ratingCount = ratingCount,
        categoryId = categoryId,
        imageUrl = "https://images.unsplash.com/$image?auto=format&fit=crop&w=900&q=70",
        addons = addons,
    )
}
