package com.example.fursatrestaurants.data.local

import com.example.fursatrestaurants.data.model.Branch
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.PriceOption
import java.util.Locale

/** Editable source catalog transcribed from the restaurant's two printed vegetarian menus. */
object OutletMenuCatalog {
    val categories = listOf(
        Category("cat_starters", "Starters"), Category("cat_chinese", "Chinese"),
        Category("cat_combos", "Combos"), Category("cat_burgers", "Burger & Sandwich"),
        Category("cat_tandoori", "Tandoori Snacks"), Category("cat_pizza_roll", "Pizza & Roll"),
        Category("cat_sabji", "Sabji / Daal"), Category("cat_paneer", "Paneer Dishes"),
        Category("cat_breads", "Roti / Naan"), Category("cat_rice", "Rice"),
        Category("cat_thali", "Thali"), Category("cat_sides", "Salad / Raita"),
        Category("cat_desserts", "Desserts"), Category("cat_beverages", "Beverages"),
    )

    private data class Dish(val category: String, val name: String, val prices: List<Pair<String, Int>>)
    private fun one(category: String, name: String, price: Int) = Dish(category, name, listOf("Regular" to price))
    private fun two(category: String, name: String, small: Int, large: Int, labels: Pair<String, String> = "Half" to "Full") =
        Dish(category, name, listOf(labels.first to small, labels.second to large))

    private val newAshok = listOf(
        one("cat_starters", "Pav Bhaji", 100), one("cat_starters", "Aloo Pakoda", 100), one("cat_starters", "Paneer Pakoda", 140), one("cat_starters", "Pyaz Pakoda", 100), one("cat_starters", "French Fries", 80), one("cat_starters", "Vegetable Maggi", 60), one("cat_starters", "Plain Maggi", 50), one("cat_starters", "White Sauce Pasta", 120), one("cat_starters", "Red Sauce Pasta", 100),
        two("cat_chinese", "Veg Noodles", 50, 100), two("cat_chinese", "Singapuri Noodles", 80, 150), two("cat_chinese", "Chilli Garlic Noodles", 70, 120), two("cat_chinese", "Paneer Noodles", 80, 140), two("cat_chinese", "Spring Roll", 80, 140), two("cat_chinese", "Chilli Paneer Dry / Gravy", 120, 190), two("cat_chinese", "Manchurian Dry / Gravy", 110, 180), two("cat_chinese", "Crispy Chilli Potato", 80, 130), two("cat_chinese", "Honey Chilli Potato", 90, 140), two("cat_chinese", "Veg Fried Rice", 60, 110), two("cat_chinese", "Singapuri Fried Rice", 90, 160), two("cat_chinese", "Paneer Fried Rice", 80, 140),
        one("cat_beverages", "Cold Drink (MRP)", 0), one("cat_beverages", "Adrak / Elaichi Chai", 20), one("cat_beverages", "Hot Coffee", 40), one("cat_beverages", "Cold Coffee", 70), one("cat_beverages", "Chocolate Shake", 90), one("cat_beverages", "Oreo Shake", 90), one("cat_beverages", "Black Currant Shake", 90),
        one("cat_burgers", "Cheese Burger", 60), one("cat_burgers", "Paneer Patty Burger", 80), one("cat_burgers", "Chilli Lava Burger", 70), one("cat_burgers", "Cheese Grilled Sandwich", 80), one("cat_burgers", "Paneer Grilled Sandwich", 90),
        one("cat_combos", "Manchurian + Fried Rice", 150), one("cat_combos", "Chilli Paneer + Fried Rice", 160), one("cat_combos", "Veg Noodles + Chilli Paneer", 150), one("cat_combos", "Veg Noodles + Manchurian", 140), one("cat_combos", "Rajma Chawal", 80), one("cat_combos", "Paneer Chawal", 100), one("cat_combos", "Dal Chawal", 80), one("cat_combos", "Kadhi Chawal", 90), one("cat_combos", "Chhole Chawal", 80), one("cat_combos", "Chur Chur Naan with Chhole", 180),
        one("cat_pizza_roll", "Capsicum Classic Pizza", 120), one("cat_pizza_roll", "Corn Classic Pizza", 120), one("cat_pizza_roll", "Onion Classic Pizza", 120), one("cat_pizza_roll", "Paneer Classic Pizza", 140), one("cat_pizza_roll", "Farm House Pizza", 180), one("cat_pizza_roll", "Veg Roll", 60), one("cat_pizza_roll", "Aloo Kabab Roll", 100), one("cat_pizza_roll", "Paneer Bhurji Roll", 140), one("cat_pizza_roll", "Soya Chaap Roll", 120), one("cat_pizza_roll", "Cheese Roll", 90),
        two("cat_tandoori", "Malai Chaap", 120, 200), two("cat_tandoori", "Masala Chaap", 120, 190), two("cat_tandoori", "Achari Chaap", 120, 190), two("cat_tandoori", "Paneer Tikka", 160, 220), two("cat_tandoori", "Malai Paneer Tikka", 180, 240),
        one("cat_desserts", "Gulab Jamun (2 pcs)", 40), one("cat_desserts", "Rasmalai (1 pc)", 50),
        two("cat_sabji", "Dal Fry (Peeli Dal)", 70, 120), two("cat_sabji", "Makhani Daal", 100, 160), two("cat_sabji", "Mix Vegetable", 100, 160), two("cat_sabji", "Chhole Ki Sabji", 90, 130), two("cat_sabji", "Rajma Masala", 90, 130), two("cat_sabji", "Aaloo Gobhi", 70, 110), two("cat_sabji", "Aaloo Shimla Mirch", 70, 110), two("cat_sabji", "Tawa Soya Chaap", 100, 170), two("cat_sabji", "Kadhi Pakoda", 80, 120), two("cat_sabji", "Bhindi Masala", 80, 120), two("cat_sabji", "Baigan Ka Bharta", 80, 120),
        two("cat_paneer", "Matar Paneer", 120, 190), two("cat_paneer", "Shahi Paneer", 120, 190), two("cat_paneer", "Kadhai Paneer", 120, 190), two("cat_paneer", "Paneer Butter Masala", 120, 190), two("cat_paneer", "Paneer Bhurji", 160, 240), two("cat_paneer", "Paneer Lababdar", 120, 190), two("cat_paneer", "Paneer Do Pyaza", 130, 200), two("cat_paneer", "Paneer Tikka Masala", 160, 240),
        one("cat_sides", "Green Salad", 80), one("cat_sides", "Plain Dahi", 30), one("cat_sides", "Boondi Raita", 50), one("cat_sides", "Vegetable Raita", 70),
        one("cat_breads", "Tawa Roti", 6), one("cat_breads", "Butter Tawa Roti", 8), one("cat_breads", "Tandoori Roti", 8), one("cat_breads", "Butter Tandoori Roti", 10), one("cat_breads", "Lachha Paratha", 30), one("cat_breads", "Butter Naan", 40), one("cat_breads", "Plain Naan", 35), one("cat_breads", "Stuffed Naan", 80), one("cat_breads", "Aloo Naan", 50), one("cat_breads", "Aloo Pyaz Paratha", 60), one("cat_breads", "Gobhi Paratha", 70), one("cat_breads", "Paneer Paratha", 100),
        two("cat_rice", "Plain Rice", 40, 70), two("cat_rice", "Jeera Rice", 50, 80), two("cat_rice", "Matar Pulao", 60, 110),
        one("cat_thali", "Veg Thali", 100), one("cat_thali", "Veg Deluxe Thali", 190),
    )

    private val siddharth = listOf(
        one("cat_starters", "Pav Bhaji", 125), two("cat_tandoori", "Malai Chaap", 145, 260), two("cat_tandoori", "Afghani Chaap", 145, 260), two("cat_tandoori", "Malai Paneer Tikka", 245, 415), one("cat_starters", "Red Sauce Pasta", 190), one("cat_starters", "Fried Papad", 55), one("cat_starters", "French Fries", 99), two("cat_tandoori", "Masala Chaap", 140, 255), two("cat_tandoori", "Paneer Tikka", 225, 405), one("cat_starters", "White Sauce Pasta", 195), one("cat_starters", "Masala Papad", 35), two("cat_tandoori", "Achari Chaap", 140, 255),
        two("cat_chinese", "Hakka Plain Noodles", 80, 135), two("cat_chinese", "Singapore Noodles", 90, 160), two("cat_chinese", "Paneer Noodles", 85, 155), two("cat_chinese", "Chilli Potato", 90, 140), two("cat_chinese", "Gobhi Manchurian Dry / Gravy", 135, 215), two("cat_chinese", "Veg Fried Rice", 80, 135), two("cat_chinese", "Singapore Fried Rice", 95, 165), two("cat_chinese", "Chilli Paneer Dry / Gravy", 160, 230), two("cat_chinese", "Veg Noodles", 75, 125), two("cat_chinese", "Chilli Garlic Noodles", 85, 155), two("cat_chinese", "Spring Roll", 100, 150), two("cat_chinese", "Honey Chilli Potato", 100, 150), two("cat_chinese", "Paneer Manchurian Dry / Gravy", 155, 235), two("cat_chinese", "Paneer Fried Rice", 95, 135), two("cat_chinese", "Garlic Fried Rice", 85, 135), two("cat_chinese", "Peanut Masala", 130, 200),
        one("cat_combos", "Manchurian + Fried Rice", 169), one("cat_combos", "Chilli Paneer + Fried Rice", 169), one("cat_combos", "Rajma Chawal", 129), one("cat_combos", "Kadhi Chawal", 139), one("cat_combos", "Paneer Chawal", 139), one("cat_combos", "Noodles + Manchurian", 159), one("cat_combos", "Noodles + Chilli Paneer", 159), one("cat_combos", "Chole Chawal", 119), one("cat_combos", "Dal Chawal", 119), one("cat_combos", "Vegetable Chawal", 139),
        two("cat_sabji", "Dal Fry Arhar", 95, 155), two("cat_sabji", "Chole Masala", 125, 205), two("cat_sabji", "Aloo Gobhi", 90, 150), two("cat_sabji", "Aloo Shimla Mirch", 90, 150), two("cat_sabji", "Kadhi Pakora", 125, 205), two("cat_sabji", "Baingan Ka Bharta", 100, 160), two("cat_sabji", "Matar Mushroom", 145, 265), two("cat_sabji", "Shahi Mushroom", 140, 260), two("cat_sabji", "Sev Bhaji Masala", 100, 180), two("cat_sabji", "Dal Makhani", 120, 195), two("cat_sabji", "Rajma Masala", 125, 205), two("cat_sabji", "Aloo Jeera", 90, 150), two("cat_sabji", "Tawa Chaap", 120, 200), two("cat_sabji", "Bhindi Masala", 100, 170), two("cat_sabji", "Malai Kofta", 160, 260), two("cat_sabji", "Mushroom Masala", 160, 260), two("cat_sabji", "Aloo Tamatar", 90, 150), two("cat_sabji", "Palak Paneer", 160, 270), two("cat_sabji", "Mix Vegetable", 140, 230),
        two("cat_paneer", "Shahi Paneer", 145, 240), two("cat_paneer", "Kadhai Paneer", 155, 250), two("cat_paneer", "Paneer Butter Masala", 155, 250), two("cat_paneer", "Paneer Do Pyaza", 155, 250), two("cat_paneer", "Paneer Dhania Adraki", 155, 250), two("cat_paneer", "Matar Paneer", 145, 240), two("cat_paneer", "Paneer Bhurji", 185, 290), two("cat_paneer", "Paneer Lababdar", 155, 250), two("cat_paneer", "Paneer Tikka Masala", 185, 290), two("cat_paneer", "Paneer Pasanda", 160, 275),
        one("cat_breads", "Tawa Roti", 10), one("cat_breads", "Tandoori Roti", 15), one("cat_breads", "Lachha Paratha", 40), one("cat_breads", "Plain Naan", 40), one("cat_breads", "Stuffed Naan", 100), one("cat_breads", "Missi Roti", 30), one("cat_breads", "Rumali Roti", 15), one("cat_breads", "Butter Tawa Roti", 15), one("cat_breads", "Butter Tandoori Roti", 20), one("cat_breads", "Butter Naan", 50), one("cat_breads", "Garlic Naan", 60), one("cat_breads", "Aloo Naan", 80), one("cat_breads", "Mirchi Paratha", 120),
        two("cat_rice", "Plain Rice", 60, 110), two("cat_rice", "Matar Pulao", 95, 145), two("cat_rice", "Fried Rice", 80, 135), two("cat_rice", "Jeera Rice", 80, 130), two("cat_rice", "Kaju Pulao", 115, 165),
        one("cat_thali", "Veg Thali", 120), one("cat_thali", "Deluxe Thali", 240), one("cat_sides", "Boondi Raita", 75), one("cat_sides", "Vegetable Raita", 95), one("cat_sides", "Green Salad", 225), one("cat_desserts", "Gulab Jamun (2 pcs)", 80),
    )

    val foods: List<FoodItem> = buildList {
        addAll(makeFoods(newAshok, Branch.DEFAULT_ID, "ashok"))
        addAll(makeFoods(siddharth, Branch.SIDDHARTH_ID, "siddharth"))
    }

    private fun makeFoods(dishes: List<Dish>, branchId: String, outletKey: String) = dishes.map { dish ->
        val slug = dish.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')
        val options = dish.prices.mapIndexed { index, (label, price) ->
            val optionId = label.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_')
            PriceOption(if (dish.prices.size == 1) "regular" else optionId.ifBlank { "option_$index" }, label, price.toDouble())
        }
        FoodItem(
            id = "food_${outletKey}_$slug",
            name = dish.name,
            description = "Freshly prepared vegetarian ${dish.name.lowercase(Locale.ROOT)}.",
            price = options.first().price,
            rating = 0.0,
            ratingCount = 0,
            categoryId = dish.category,
            imageUrl = imageFor(dish),
            isAvailable = options.first().price > 0.0,
            branchIds = listOf(branchId),
            priceOptions = options.takeIf { it.size > 1 }.orEmpty(),
        )
    }

    private fun imageFor(dish: Dish): String {
        val photo = when {
            "burger" in dish.name.lowercase() -> "photo-1568901346375-23c9450c58cd"
            "pizza" in dish.name.lowercase() -> "photo-1513104890138-7c749659a591"
            "fries" in dish.name.lowercase() -> "photo-1573080496219-bb080dd4f877"
            "pasta" in dish.name.lowercase() -> "photo-1473093295043-cdd812d0e601"
            "noodle" in dish.name.lowercase() || "fried rice" in dish.name.lowercase() -> "photo-1569718212165-3a8278d5f624"
            "chaap" in dish.name.lowercase() || "tikka" in dish.name.lowercase() -> "photo-1701579231320-cc2f7acad3cd"
            "paneer" in dish.name.lowercase() || dish.category == "cat_sabji" -> "photo-1631452180519-c014fe946bc7"
            dish.category == "cat_breads" -> "photo-1601050690597-df0568f70950"
            dish.category == "cat_rice" || dish.category == "cat_combos" || dish.category == "cat_thali" -> "photo-1546833999-b9f581a1996d"
            dish.category == "cat_desserts" -> "photo-1668236543090-82eba5ee5979"
            dish.category == "cat_beverages" -> "photo-1525385133512-2f3bdd039054"
            dish.category == "cat_sides" -> "photo-1512621776951-a57141f2eefd"
            dish.category == "cat_chinese" -> "photo-1606525437679-037aca74a3e9"
            else -> "photo-1546833999-b9f581a1996d"
        }
        return "https://images.unsplash.com/$photo"
    }
}
