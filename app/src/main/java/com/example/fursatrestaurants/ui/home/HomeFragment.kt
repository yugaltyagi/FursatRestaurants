package com.example.fursatrestaurants.ui.home

import android.app.Application
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.FoodItem
import com.example.fursatrestaurants.data.model.Category
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentHomeBinding
import com.example.fursatrestaurants.databinding.ItemFoodBinding
import com.example.fursatrestaurants.databinding.ItemMenuSectionBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.loadFood
import com.example.fursatrestaurants.util.money
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.widget.doAfterTextChanged
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeFragment : Fragment(R.layout.fragment_home) {
    private val viewModel: HomeViewModel by viewModels()
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private val locationHandler = Handler(Looper.getMainLooper())
    private var locationTimeout: Runnable? = null
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            captureNearbyOutlet()
        } else {
            viewModel.useSavedAddressOutlet()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentHomeBinding.bind(view)
        var scrollToTop = false
        fun makeFoodAdapter(cardWidthDp: Int? = null) = FoodAdapter(
            onOpen = { food ->
                findNavController().navigate(R.id.foodDetailFragment, bundleOf(Args.FOOD_ID to food.id))
            },
            onAdd = { food ->
                if (food.priceOptions.size > 1) {
                    findNavController().navigate(R.id.foodDetailFragment, bundleOf(Args.FOOD_ID to food.id))
                } else {
                    val added = viewModel.add(food)
                    if (!added) Snackbar.make(binding.root, R.string.unavailable, Snackbar.LENGTH_LONG).show()
                }
            },
            onIncrease = { food -> viewModel.add(food) },
            onDecrease = { food -> viewModel.decrease(food) },
            cardWidthDp = cardWidthDp,
        )
        val foods = makeFoodAdapter()
        val personalized = makeFoodAdapter(cardWidthDp = 288)
        binding.personalizedList.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.personalizedList.adapter = personalized
        val sectionHolders = linkedMapOf<String, MenuSectionHolder>()
        binding.searchInput.doAfterTextChanged {
            scrollToTop = true
            viewModel.search(it?.toString().orEmpty())
        }
        binding.vegChip.setOnClickListener { viewModel.toggleDiet(DietFilter.VEG) }
        binding.nonVegChip.setOnClickListener { viewModel.toggleDiet(DietFilter.NON_VEG) }
        binding.ratingChip.setOnClickListener { viewModel.toggleRatingFilter() }
        binding.availableChip.setOnClickListener { viewModel.toggleAvailableFilter() }
        binding.under200Chip.setOnClickListener { viewModel.toggleUnder200() }
        binding.topRatedChip.setOnClickListener { viewModel.toggleTopRated() }
        binding.sortButton.setOnClickListener {
            val sorts = MenuSort.values()
            val labels = sorts.map { it.label }.toTypedArray()
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sort dishes")
                .setSingleChoiceItems(labels, sorts.indexOf(viewModel.filters.value.sort)) { dialog, index ->
                    viewModel.setSort(sorts[index])
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        binding.clearFiltersButton.setOnClickListener { viewModel.clearFilters() }
        binding.foodList.layoutManager = LinearLayoutManager(requireContext())
        binding.foodList.adapter = foods
        binding.backToSectionsButton.setOnClickListener {
            binding.searchInput.setText("")
            viewModel.showAllCategories()
        }
        binding.deliveryLocationCard.addPressFeedback()
        binding.homeHeroCard.addPressFeedback()
        binding.deliveryLocationCard.setOnClickListener { findNavController().navigate(R.id.addressBookFragment) }
        binding.homeHeroCard.setOnClickListener {
            binding.homeScroll.smoothScrollTo(0, binding.sectionsContainer.top)
        }
        selectNearbyOutlet()

        collectStarted {
            launch { viewModel.greeting.collect { binding.greeting.text = getString(R.string.hello_name, it) } }
            launch { viewModel.deliveryLocation.collect { binding.deliveryLocation.text = it } }
            launch {
                viewModel.foodRows.collect { list ->
                    list.firstOrNull()?.food?.let { binding.homeHeroImage.loadFood(it.imageUrl, targetWidth = 960) }
                    foods.submitList(list) {
                        if (scrollToTop) binding.foodList.scrollToPosition(0)
                        scrollToTop = false
                    }
                }
            }
            launch {
                viewModel.recommendations.collect { list ->
                    personalized.submitList(list)
                    val visible = list.isNotEmpty() && viewModel.selectedCategory.value == HomeViewModel.ALL &&
                        viewModel.query.value.isBlank() && !viewModel.hasActiveFilters.value
                    binding.personalizedTitle.isVisible = visible
                    binding.personalizedList.isVisible = visible
                }
            }
            launch {
                viewModel.filters.collect { filters ->
                    binding.vegChip.isChecked = filters.diet == DietFilter.VEG
                    binding.nonVegChip.isChecked = filters.diet == DietFilter.NON_VEG
                    binding.ratingChip.isChecked = filters.minimumRating
                    binding.availableChip.isChecked = filters.availableOnly
                    binding.under200Chip.isChecked = filters.under200
                    binding.topRatedChip.isChecked = filters.sort == MenuSort.RATING
                    binding.sortButton.text = "Sort: ${filters.sort.label}"
                    binding.clearFiltersButton.isVisible = filters != MenuFilters()
                }
            }
            launch {
                viewModel.sections.collect { rows ->
                    val currentIds = rows.mapTo(mutableSetOf()) { it.category.id }
                    sectionHolders.keys.toList().filterNot { it in currentIds }.forEach { categoryId ->
                        sectionHolders.remove(categoryId)?.let { holder -> binding.sectionsContainer.removeView(holder.binding.root) }
                    }
                    rows.forEachIndexed { index, row ->
                        val holder = sectionHolders.getOrPut(row.category.id) {
                            val sectionBinding = ItemMenuSectionBinding.inflate(layoutInflater, binding.sectionsContainer, false)
                            val sectionAdapter = makeFoodAdapter(cardWidthDp = if (row.horizontal) 288 else null)
                            sectionBinding.sectionFoods.layoutManager = LinearLayoutManager(
                                requireContext(),
                                if (row.horizontal) LinearLayoutManager.HORIZONTAL else LinearLayoutManager.VERTICAL,
                                false,
                            )
                            sectionBinding.sectionFoods.layoutParams = sectionBinding.sectionFoods.layoutParams.apply {
                                val heightDp = if (row.horizontal) 154 else 320
                                height = (resources.displayMetrics.density * heightDp).toInt()
                            }
                            sectionBinding.sectionFoods.adapter = sectionAdapter
                            MenuSectionHolder(sectionBinding, sectionAdapter, row.horizontal)
                        }
                        holder.binding.sectionTitle.text = row.category.name
                        holder.binding.viewAllButton.setOnClickListener {
                            scrollToTop = true
                            viewModel.showCategory(row.category.id)
                        }
                        holder.adapter.submitList(if (holder.horizontal) row.items else row.items.take(2))
                        val attachedIndex = binding.sectionsContainer.indexOfChild(holder.binding.root)
                        if (attachedIndex != index) {
                            if (attachedIndex >= 0) binding.sectionsContainer.removeViewAt(attachedIndex)
                            binding.sectionsContainer.addView(holder.binding.root, index)
                        }
                    }
                }
            }
            launch {
                combine(viewModel.selectedCategory, viewModel.query, viewModel.hasActiveFilters) { categoryId, query, filtersActive ->
                    Triple(categoryId, query, filtersActive)
                }.collect { (categoryId, query, filtersActive) ->
                        val sectionsMode = categoryId == HomeViewModel.ALL && query.isBlank() && !filtersActive
                        binding.recommendationsTitle.isVisible = sectionsMode
                        binding.sectionsContainer.isVisible = sectionsMode
                        val personalizedVisible = sectionsMode && viewModel.recommendations.value.isNotEmpty()
                        binding.personalizedTitle.isVisible = personalizedVisible
                        binding.personalizedList.isVisible = personalizedVisible
                        binding.categoryViewHeader.isVisible = !sectionsMode
                        binding.foodList.isVisible = !sectionsMode
                        binding.categoryViewTitle.text = when {
                            query.isNotBlank() -> "Search results"
                            categoryId == HomeViewModel.ALL -> "Filtered dishes"
                            else -> viewModel.categoryName(categoryId)
                        }
                        if (scrollToTop) {
                            binding.homeScroll.smoothScrollTo(0, if (sectionsMode) binding.sectionsContainer.top else binding.categoryViewHeader.top)
                            if (!sectionsMode) binding.foodList.scrollToPosition(0)
                            scrollToTop = false
                        }
                    }
            }
            launch { viewModel.loading.collect { binding.progress.isVisible = it } }
            launch {
                viewModel.message.collect { message ->
                    binding.menuMessage.isVisible = !message.isNullOrBlank()
                    binding.menuMessage.text = message
                }
            }
            launch {
                combine(viewModel.foods, viewModel.loading, viewModel.query, viewModel.selectedCategory, viewModel.hasActiveFilters) { items, loading, query, categoryId, filtersActive ->
                    when {
                        items.isNotEmpty() || loading -> null
                        query.isNotBlank() -> getString(R.string.no_search_results)
                        categoryId == HomeViewModel.ALL && filtersActive -> "No dishes match these filters."
                        categoryId != HomeViewModel.ALL -> "No dishes in this category yet."
                        else -> getString(R.string.menu_empty)
                    }
                }.collect { empty ->
                    binding.emptyText.isVisible = empty != null
                    if (empty != null) binding.emptyText.text = empty
                }
            }
        }
    }

    private fun selectNearbyOutlet() {
        // The Home view can be recreated when returning from Cart or another screen.
        // Keep the outlet resolved for the lifetime of this HomeViewModel so that
        // navigation does not trigger another location lookup or delay the menu.
        if (!viewModel.beginOutletResolution()) return
        val context = requireContext()
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) captureNearbyOutlet() else {
            Snackbar.make(requireView(), "Allow location to show only the nearest outlet’s menu.", Snackbar.LENGTH_LONG).show()
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    @SuppressLint("MissingPermission")
    private fun captureNearbyOutlet() {
        if (!isAdded) return
        val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = manager
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        }
        if (provider == null) {
            viewModel.useSavedAddressOutlet()
            return
        }
        fun finish(location: Location?) {
            locationTimeout?.let(locationHandler::removeCallbacks)
            locationTimeout = null
            locationListener?.let { listener -> runCatching { manager.removeUpdates(listener) } }
            locationListener = null
            if (location != null && isRecentAccurateLocation(location)) viewModel.useNearbyLocation(location.latitude, location.longitude)
            else viewModel.useSavedAddressOutlet()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                manager.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(requireContext())) { location -> finish(location) }
            }.onFailure { finish(null) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = finish(location)
                @Deprecated("Deprecated in Android") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = finish(null)
            }
            locationListener = listener
            locationTimeout = Runnable { finish(null) }.also { locationHandler.postDelayed(it, 8_000L) }
            @Suppress("DEPRECATION")
            runCatching { manager.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
                .onFailure { finish(null) }
        }
    }

    private fun isRecentAccurateLocation(location: Location): Boolean {
        val ageMs = (System.currentTimeMillis() - location.time).coerceAtLeast(0L)
        return ageMs <= 120_000L && location.accuracy <= 1_500f
    }

    override fun onDestroyView() {
        locationTimeout?.let(locationHandler::removeCallbacks)
        locationTimeout = null
        locationListener?.let { listener -> runCatching { locationManager?.removeUpdates(listener) } }
        locationListener = null
        locationManager = null
        super.onDestroyView()
    }
}

private data class MenuSectionHolder(
    val binding: ItemMenuSectionBinding,
    val adapter: FoodAdapter,
    val horizontal: Boolean,
)

private fun View.addPressFeedback() {
    setOnTouchListener { target, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> target.animate().scaleX(0.985f).scaleY(0.985f).setDuration(90L).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                target.animate().scaleX(1f).scaleY(1f).setDuration(150L).start()
        }
        false
    }
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    private val selected = MutableStateFlow(ALL)
    private val _filters = MutableStateFlow(MenuFilters())
    val filters = _filters.asStateFlow()
    val hasActiveFilters = filters.map { it != MenuFilters() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val selectedCategory = selected.asStateFlow()
    private val _query = MutableStateFlow("")
    val query = _query.asStateFlow()
    private val _outletResolved = MutableStateFlow(false)
    private val currentCoordinates = MutableStateFlow<Pair<Double, Double>?>(null)
    val loading = combine(container.menu.loading, _outletResolved) { menuLoading, outletResolved -> menuLoading || !outletResolved }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val message = container.menu.message
    private val selectedBranchId = combine(container.auth.session, container.branches.branches, currentCoordinates, _outletResolved) { session, branches, coordinates, resolved ->
        if (!resolved) return@combine ""
        val nearby = coordinates?.let { (latitude, longitude) -> container.branches.nearest(latitude, longitude) }
        val user = (session as? Session.Ready)?.user
        val address = user?.savedAddresses?.firstOrNull { it.isDefault }
            ?: user?.savedAddresses?.firstOrNull()
        val addressBranch = address?.latitude?.let { lat ->
            address.longitude?.let { lon -> container.branches.nearest(lat, lon) }
        } ?: branches.firstOrNull { it.id == com.example.fursatrestaurants.data.model.Branch.DEFAULT_ID }
        (nearby ?: addressBranch)?.id ?: com.example.fursatrestaurants.data.model.Branch.DEFAULT_ID
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    val deliveryLocation = combine(container.branches.branches, selectedBranchId, currentCoordinates, _outletResolved) { branches, branchId, coordinates, resolved ->
        if (!resolved) return@combine "Finding nearest outlet…"
        val branch = branches.firstOrNull { it.id == branchId }
        if (branch == null) "Outlet location unavailable"
        else buildString {
            append(branch.name)
            append("\n")
            append(branch.address)
            append(if (coordinates != null) "\nBased on current location" else "\nBased on saved delivery address")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")
    private val outletFoods = combine(container.menu.foods, selectedBranchId) { foods, branchId ->
        if (branchId.isBlank()) emptyList() else foods.filter { branchId in it.branchIds }
    }
    private val availableFoodIds = combine(
        outletFoods,
        selectedBranchId,
        container.branches.availability,
        container.branches.inventory,
    ) { foods, branchId, availability, inventory ->
        foods.asSequence().filter { food ->
            food.isAvailable &&
                availability.firstOrNull { it.branchId == branchId && it.foodId == food.id }?.isAvailable != false &&
                inventory.firstOrNull { it.branchId == branchId && it.foodId == food.id }?.availablePortions != 0
        }.map { it.id }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())
    private val searchMatches = combine(outletFoods, container.menu.categories, selected, _query) { outletMenu, categories, category, query ->
        val term = query.trim()
        outletMenu.filter { food ->
                val categoryName = categories.firstOrNull { it.id == food.categoryId }?.name.orEmpty()
                (category == ALL || food.categoryId == category) &&
                (term.isEmpty() || food.name.contains(term, true) || food.description.contains(term, true) || categoryName.contains(term, true))
        }
    }
    val foods = combine(searchMatches, availableFoodIds, _filters) { matched, availableIds, filters ->
        matched.asSequence()
            .filter { food -> when (filters.diet) {
                DietFilter.ANY -> true
                DietFilter.VEG -> food.isVegetarian
                DietFilter.NON_VEG -> !food.isVegetarian
            } }
            .filter { food -> !filters.minimumRating || (food.ratingCount > 0 && food.rating >= 4.0) }
            .filter { food -> !filters.availableOnly || food.id in availableIds }
            .filter { food -> !filters.under200 || (food.priceOptions.minOfOrNull { it.price } ?: food.price) < 200.0 }
            .let { list -> when (filters.sort) {
                MenuSort.PRICE -> list.sortedBy { it.priceOptions.minOfOrNull { option -> option.price } ?: it.price }
                MenuSort.RATING -> list.sortedWith(compareByDescending<com.example.fursatrestaurants.data.model.FoodItem> { it.rating }.thenByDescending { it.ratingCount })
                MenuSort.POPULARITY -> list.sortedWith(compareByDescending<com.example.fursatrestaurants.data.model.FoodItem> { it.ratingCount }.thenByDescending { it.rating })
            } }
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val foodRows = combine(foods, container.cart.items, availableFoodIds) { menuFoods, cartItems, availableIds ->
        menuFoods.map { food ->
            val quantity = if (food.priceOptions.size > 1) 0 else cartItems.firstOrNull { it.foodId == food.id && it.addonIds.isEmpty() }?.quantity ?: 0
            FoodRow(food, quantity, food.id in availableIds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val sections = combine(container.menu.categories, foods, container.cart.items, availableFoodIds) { categories, menuFoods, cartItems, availableIds ->
        categories.mapNotNull { category ->
            val categoryFoods = menuFoods.filter { it.categoryId == category.id }
            if (categoryFoods.isEmpty()) null else MenuSectionRow(category, categoryFoods.map { food ->
                val quantity = if (food.priceOptions.size > 1) 0 else
                    cartItems.firstOrNull { it.foodId == food.id && it.addonIds.isEmpty() }?.quantity ?: 0
                FoodRow(food, quantity, food.id in availableIds)
            }, category.isHorizontalPreview())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recommendations = combine(outletFoods, availableFoodIds, container.orders.orders, container.auth.session, container.cart.items) { menuFoods, availableIds, orders, session, cartItems ->
        val userId = (session as? Session.Ready)?.user?.id
        val categoryScores = mutableMapOf<String, Int>()
        val foodsById = menuFoods.associateBy { it.id }
        if (userId != null) {
            orders.asSequence().filter { it.userId == userId && it.status != com.example.fursatrestaurants.data.model.OrderStatus.REJECTED }
                .flatMap { it.items.asSequence() }
                .forEach { line -> foodsById[line.foodId]?.let { food ->
                    categoryScores[food.categoryId] = (categoryScores[food.categoryId] ?: 0) + line.quantity
                } }
        }
        menuFoods.asSequence().filter { it.id in availableIds }
            .sortedWith(compareByDescending<com.example.fursatrestaurants.data.model.FoodItem> { categoryScores[it.categoryId] ?: 0 }
                .thenByDescending { it.rating }
                .thenByDescending { it.ratingCount })
            .take(8)
            .map { food ->
                val quantity = if (food.priceOptions.size > 1) 0 else cartItems.firstOrNull { it.foodId == food.id && it.addonIds.isEmpty() }?.quantity ?: 0
                FoodRow(food, quantity, true)
            }
            .toList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val greeting = container.auth.session.map { session ->
        val name = (session as? Session.Ready)?.user?.name?.substringBefore(" ").orEmpty()
        name.ifBlank { "there" }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "there")

    fun showCategory(id: String) {
        selected.value = id
        _query.value = ""
    }

    fun showAllCategories() {
        selected.value = ALL
    }

    fun categoryName(id: String): String = container.menu.categoryName(id)

    private fun Category.isHorizontalPreview(): Boolean {
        val key = "$id $name".lowercase()
        return listOf("drink", "beverage", "starter", "chinese", "combo").any(key::contains)
    }

    fun search(text: String) {
        _query.value = text
    }

    fun toggleDiet(diet: DietFilter) {
        _filters.value = _filters.value.copy(diet = if (_filters.value.diet == diet) DietFilter.ANY else diet)
    }

    fun toggleRatingFilter() { _filters.value = _filters.value.copy(minimumRating = !_filters.value.minimumRating) }
    fun toggleAvailableFilter() { _filters.value = _filters.value.copy(availableOnly = !_filters.value.availableOnly) }
    fun toggleUnder200() { _filters.value = _filters.value.copy(under200 = !_filters.value.under200) }
    fun toggleTopRated() {
        _filters.value = _filters.value.copy(sort = if (_filters.value.sort == MenuSort.RATING) MenuSort.POPULARITY else MenuSort.RATING)
    }
    fun setSort(sort: MenuSort) { _filters.value = _filters.value.copy(sort = sort) }
    fun clearFilters() { _filters.value = MenuFilters() }

    /** Returns true only when this screen still needs its one-time outlet lookup. */
    fun beginOutletResolution(): Boolean {
        if (_outletResolved.value) return false
        selected.value = ALL
        _outletResolved.value = false
        return true
    }

    fun useNearbyLocation(latitude: Double, longitude: Double) {
        currentCoordinates.value = latitude to longitude
        _outletResolved.value = true
    }

    fun useSavedAddressOutlet() {
        currentCoordinates.value = null
        _outletResolved.value = true
    }

    fun add(food: FoodItem): Boolean = container.cart.add(food, 1, emptyList())

    fun decrease(food: FoodItem) {
        val line = container.cart.currentItems().firstOrNull { it.foodId == food.id && it.addonIds.isEmpty() } ?: return
        if (line.quantity <= 1) container.cart.remove(line.key) else container.cart.setQuantity(line.key, line.quantity - 1)
    }

    companion object {
        const val ALL = "all"
    }
}

data class FoodRow(val food: FoodItem, val quantity: Int, val available: Boolean = true)
data class MenuSectionRow(val category: Category, val items: List<FoodRow>, val horizontal: Boolean)

enum class DietFilter { ANY, VEG, NON_VEG }
enum class MenuSort(val label: String) {
    POPULARITY("Popularity"),
    PRICE("Price: low to high"),
    RATING("Rating"),
}
data class MenuFilters(
    val diet: DietFilter = DietFilter.ANY,
    val minimumRating: Boolean = false,
    val availableOnly: Boolean = true,
    val under200: Boolean = false,
    val sort: MenuSort = MenuSort.POPULARITY,
)

private class FoodAdapter(
    private val onOpen: (FoodItem) -> Unit,
    private val onAdd: (FoodItem) -> Unit,
    private val onIncrease: (FoodItem) -> Unit,
    private val onDecrease: (FoodItem) -> Unit,
    private val cardWidthDp: Int? = null,
) : ListAdapter<FoodRow, FoodAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemFoodBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        cardWidthDp?.let { widthDp ->
            val density = parent.resources.displayMetrics.density
            binding.root.layoutParams = RecyclerView.LayoutParams(
                (widthDp * density).toInt(),
                RecyclerView.LayoutParams.WRAP_CONTENT,
            ).apply { marginEnd = (12 * density).toInt() }
        }
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemFoodBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: FoodRow) {
            val food = row.food
            binding.foodName.text = food.name
            binding.foodDescription.text = food.description
            binding.foodRating.text = "${food.rating} ★"
            binding.foodPrice.text = if (food.priceOptions.size > 1) "From ${money(food.priceOptions.minOf { it.price })}" else money(food.price)
            binding.foodImage.loadFood(food.imageUrl)
            binding.foodImage.contentDescription = binding.root.context.getString(R.string.cd_food_image, food.name)
            binding.root.addPressFeedback()
            binding.root.setOnClickListener { onOpen(food) }
            binding.addButton.isVisible = row.quantity == 0
            binding.addButton.isEnabled = row.available
            binding.quantityControl.isVisible = row.quantity > 0
            binding.quantityValue.text = row.quantity.toString()
            binding.addButton.setOnClickListener { onAdd(food) }
            binding.addButton.text = when {
                !row.available -> "Unavailable"
                food.priceOptions.size > 1 -> "Choose"
                else -> binding.root.context.getString(R.string.add)
            }
            binding.decreaseButton.setOnClickListener { onDecrease(food) }
            binding.increaseButton.setOnClickListener { onIncrease(food) }
            binding.increaseButton.isEnabled = row.available
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<FoodRow>() {
            override fun areItemsTheSame(oldItem: FoodRow, newItem: FoodRow) = oldItem.food.id == newItem.food.id
            override fun areContentsTheSame(oldItem: FoodRow, newItem: FoodRow) = oldItem == newItem
        }
    }
}
