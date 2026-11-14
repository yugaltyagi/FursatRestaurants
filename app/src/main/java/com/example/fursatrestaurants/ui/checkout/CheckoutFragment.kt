package com.example.fursatrestaurants.ui.checkout

import android.app.Application
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentCheckoutBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.bindTotals
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.orderArgs
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Pricing
import com.example.fursatrestaurants.util.Validators
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CheckoutFragment : Fragment(R.layout.fragment_checkout) {
    private val viewModel: CheckoutViewModel by viewModels()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private var locationCancellation: CancellationSignal? = null
    private var locationTimeout: Runnable? = null
    private var locationRequestActive = false
    private var deliveryLatitude: Double? = null
    private var deliveryLongitude: Double? = null
    private var deliveryAccuracyMeters: Int? = null
    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            captureLocation()
        } else if (isAdded) {
            snack(getString(R.string.location_permission_needed))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCheckoutBinding.bind(view)
        binding.toolbar.back(getString(R.string.checkout))
        val user = viewModel.user
        if (binding.nameInput.text.isNullOrBlank()) binding.nameInput.setText(user?.name.orEmpty())
        if (binding.phoneInput.text.isNullOrBlank()) binding.phoneInput.setText(user?.phone.orEmpty())
        if (binding.addressInput.text.isNullOrBlank()) binding.addressInput.setText(user?.address.orEmpty())

        binding.locationButton.setOnClickListener {
            val hasLocationPermission = hasLocationPermission()
            if (hasLocationPermission) {
                captureLocation()
            } else {
                locationPermission.launch(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                )
            }
        }

        binding.placeOrderButton.setOnClickListener {
            val name = binding.nameInput.text?.toString().orEmpty()
            val phone = binding.phoneInput.text?.toString().orEmpty()
            val address = binding.addressInput.text?.toString().orEmpty()
            binding.nameLayout.error = if (Validators.isName(name)) null else getString(R.string.error_name)
            binding.phoneLayout.error = if (Validators.isPhone(phone)) null else getString(R.string.error_phone)
            binding.addressLayout.error = if (Validators.isAddress(address)) null else getString(R.string.error_address)
            if (binding.nameLayout.error != null || binding.phoneLayout.error != null || binding.addressLayout.error != null) return@setOnClickListener
            binding.placeOrderButton.isEnabled = false
            viewModel.place(name, phone, address, deliveryLatitude, deliveryLongitude)
        }

        collectStarted {
            launch {
                viewModel.summary.collect { summary ->
                    binding.summaryText.text = summary.lines.ifBlank { getString(R.string.cart_empty) }
                    binding.totals.bindTotals(summary.subtotal)
                    binding.placeOrderButton.text = getString(R.string.place_order) + " · " + money(Pricing.total(summary.subtotal))
                    if (summary.subtotal <= 0.0) binding.placeOrderButton.isEnabled = false
                }
            }
            launch {
                viewModel.events.collect { event ->
                    binding.placeOrderButton.isEnabled = true
                    when (event) {
                        is CheckoutEvent.Placed -> {
                            val options = NavOptions.Builder()
                                .setPopUpTo(R.id.homeFragment, false)
                                .build()
                            findNavController().navigate(R.id.confirmationFragment, orderArgs(event.orderId), options)
                        }
                        is CheckoutEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        cancelLocationRequest()
        super.onDestroyView()
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun captureLocation() {
        if (!isAdded || !hasLocationPermission()) return
        cancelLocationRequest()
        val currentBinding = FragmentCheckoutBinding.bind(requireView())
        currentBinding.locationButton.isEnabled = false
        currentBinding.placeOrderButton.isEnabled = false
        currentBinding.locationStatus.setText(R.string.location_fetching)
        val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = manager
        val precise = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val provider = when {
            precise && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> manager.getProviders(true).firstOrNull()
        }
        if (provider == null) {
            locationRequestActive = true
            onLocationReceived(null)
            return
        }
        locationRequestActive = true
        locationTimeout = Runnable { onLocationReceived(null) }.also { mainHandler.postDelayed(it, LOCATION_TIMEOUT_MS) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cancellation = CancellationSignal()
            locationCancellation = cancellation
            runCatching {
                manager.getCurrentLocation(provider, cancellation, requireContext().mainExecutor) { location ->
                    onLocationReceived(location)
                }
            }.onFailure { onLocationReceived(null) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = onLocationReceived(location)
                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            locationListener = listener
            @Suppress("DEPRECATION")
            runCatching { manager.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
                .onFailure { onLocationReceived(null) }
        }
    }

    private fun onLocationReceived(location: Location?) {
        if (!locationRequestActive) return
        locationRequestActive = false
        locationTimeout?.let(mainHandler::removeCallbacks)
        locationTimeout = null
        locationCancellation?.cancel()
        locationCancellation = null
        locationListener?.let { listener -> runCatching { locationManager?.removeUpdates(listener) } }
        locationListener = null
        if (!isAdded || view == null) return
        val binding = FragmentCheckoutBinding.bind(requireView())
        binding.locationButton.isEnabled = true
        binding.placeOrderButton.isEnabled = true
        if (location == null) {
            deliveryLatitude = null
            deliveryLongitude = null
            deliveryAccuracyMeters = null
            binding.locationStatus.setText(R.string.location_not_found)
            return
        }
        deliveryLatitude = location.latitude
        deliveryLongitude = location.longitude
        deliveryAccuracyMeters = location.accuracy.toInt().coerceAtLeast(1)
        binding.locationStatus.text = getString(R.string.location_saved, deliveryAccuracyMeters)
    }

    private fun cancelLocationRequest() {
        locationRequestActive = false
        locationTimeout?.let(mainHandler::removeCallbacks)
        locationTimeout = null
        locationCancellation?.cancel()
        locationCancellation = null
        locationListener?.let { listener -> runCatching { locationManager?.removeUpdates(listener) } }
        locationListener = null
        locationManager = null
    }

    private companion object {
        const val LOCATION_TIMEOUT_MS = 25_000L
    }
}

data class CheckoutSummary(val lines: String, val subtotal: Double)

sealed interface CheckoutEvent {
    data class Placed(val orderId: String) : CheckoutEvent
    data class Message(val text: String) : CheckoutEvent
}

class CheckoutViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    val user = (container.auth.session.value as? Session.Ready)?.user
    val summary = container.cart.items.map { items -> items.toSummary() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.cart.currentItems().toSummary())
    private val _events = MutableSharedFlow<CheckoutEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()
    private var placing = false

    fun place(name: String, phone: String, address: String, latitude: Double?, longitude: Double?) {
        if (placing) return
        placing = true
        viewModelScope.launch {
            val result = container.orders.place(name, phone, address, latitude, longitude)
            placing = false
            result.onSuccess { _events.emit(CheckoutEvent.Placed(it.id)) }
                .onFailure { _events.emit(CheckoutEvent.Message(it.message ?: "Could not place the order")) }
        }
    }
}

private fun List<com.example.fursatrestaurants.data.model.CartItem>.toSummary(): CheckoutSummary {
    val lines = joinToString("\n") { item ->
        val addons = if (item.addonSummary.isBlank()) "" else " (${item.addonSummary})"
        "${item.quantity} × ${item.name}$addons"
    }
    return CheckoutSummary(lines, Pricing.subtotal(this))
}
