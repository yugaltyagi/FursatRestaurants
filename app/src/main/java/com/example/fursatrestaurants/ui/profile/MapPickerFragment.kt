package com.example.fursatrestaurants.ui.address

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.databinding.FragmentMapPickerBinding
import com.example.fursatrestaurants.ui.common.back
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MapPickerFragment : Fragment(R.layout.fragment_map_picker) {
    private var googleMap: GoogleMap? = null
    private var selected: LatLng? = null
    private var hasSavedPoint = false
    private var userMovedMap = false
    private var addressLookupSequence = 0
    private var selectedAddress: String? = null
    private var locationRequestSequence = 0
    private var hasRecentLocationThisRequest = false
    private var lastAppliedLocation: Location? = null
    private val locationHandler = Handler(Looper.getMainLooper())
    private var locationListener: LocationListener? = null
    private var locationTimeout: Runnable? = null

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val map = googleMap
        if (granted && map != null) {
            enableLocationLayer(map)
            if (!hasSavedPoint) centerOnCurrentLocation(map)
        } else if (isAdded && view != null) {
            FragmentMapPickerBinding.bind(requireView()).instructions
                .setText(R.string.map_location_permission_denied)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentMapPickerBinding.bind(view)
        binding.toolbar.back(getString(R.string.map_picker_title))
        val args = requireArguments()
        val latitude = args.getString(ARG_LATITUDE)?.toDoubleOrNull()
        val longitude = args.getString(ARG_LONGITUDE)?.toDoubleOrNull()
        hasSavedPoint = latitude != null && longitude != null && latitude in -90.0..90.0 && longitude in -180.0..180.0
        if (hasSavedPoint) selected = LatLng(latitude!!, longitude!!)
        renderSelected(binding)

        val apiKeyMissing = runCatching {
            val appInfo = requireContext().packageManager.getApplicationInfo(
                requireContext().packageName,
                PackageManager.GET_META_DATA,
            )
            appInfo.metaData?.getString("com.google.android.geo.API_KEY").isNullOrBlank()
        }.getOrDefault(true)

        if (apiKeyMissing) {
            binding.mapMessage.visibility = View.VISIBLE
            binding.mapMessage.setText(R.string.map_api_key_missing)
            binding.centerPin.isVisible = false
            binding.myLocationButton.isVisible = false
        } else {
            val mapFragment = SupportMapFragment.newInstance()
            childFragmentManager.commit { replace(R.id.mapHost, mapFragment) }
            mapFragment.getMapAsync { map -> configureMap(map, binding) }
        }

        binding.myLocationButton.setOnClickListener {
            val map = googleMap ?: return@setOnClickListener
            if (hasLocationPermission()) {
                enableLocationLayer(map)
                centerOnCurrentLocation(map)
            } else {
                locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
        binding.usePinButton.setOnClickListener {
            val point = selected ?: return@setOnClickListener
            if (args.getBoolean(ARG_OPEN_EDITOR)) {
                findNavController().navigate(
                    R.id.addressEditorFragment,
                    bundleOf(
                        AddressEditorFragment.ARG_ADDRESS_ID to "",
                        AddressEditorFragment.ARG_LATITUDE to point.latitude.toString(),
                        AddressEditorFragment.ARG_LONGITUDE to point.longitude.toString(),
                    ),
                    navOptions { popUpTo(R.id.mapPickerFragment) { inclusive = true } },
                )
                return@setOnClickListener
            }
            findNavController().previousBackStackEntry?.savedStateHandle?.set(
                RESULT_PIN,
                bundleOf(RESULT_LATITUDE to point.latitude, RESULT_LONGITUDE to point.longitude),
            )
            findNavController().navigateUp()
        }
    }

    private fun configureMap(map: GoogleMap, binding: FragmentMapPickerBinding) {
        if (view == null) return
        googleMap = map
        map.uiSettings.isZoomControlsEnabled = true
        map.uiSettings.isMapToolbarEnabled = false
        map.setOnCameraMoveStartedListener { reason ->
            userMovedMap = reason == GoogleMap.OnCameraMoveStartedListener.REASON_GESTURE
            if (userMovedMap) {
                locationRequestSequence++
                hasRecentLocationThisRequest = false
                lastAppliedLocation = null
                cancelLegacyLocationRequest()
            }
        }
        map.setOnCameraIdleListener {
            if (userMovedMap) {
                selected = map.cameraPosition.target
                renderSelected(binding)
                lookupAddress(map.cameraPosition.target)
            }
            userMovedMap = false
        }
        val start = selected ?: DEFAULT_LOCATION
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(start, if (selected == null) 15f else 17f))
        selected?.let(::lookupAddress)
        binding.mapMessage.visibility = View.GONE
        if (hasLocationPermission()) {
            enableLocationLayer(map)
            if (!hasSavedPoint) centerOnCurrentLocation(map)
        } else {
            locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @Suppress("MissingPermission")
    private fun enableLocationLayer(map: GoogleMap) {
        if (view == null || !hasLocationPermission()) return
        runCatching { map.isMyLocationEnabled = true }
    }

    @Suppress("MissingPermission")
    private fun centerOnCurrentLocation(map: GoogleMap) {
        if (view == null || !hasLocationPermission()) return
        cancelLegacyLocationRequest()
        val sequence = ++locationRequestSequence
        hasRecentLocationThisRequest = false
        lastAppliedLocation = null
        val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val recentLocation = providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.filter(::isFastCachedLocation).minByOrNull { it.accuracy }
        if (recentLocation != null) {
            hasRecentLocationThisRequest = true
            setCurrentLocation(map, recentLocation)
            FragmentMapPickerBinding.bind(requireView()).instructions.setText(R.string.map_location_updating)
        }
        if (providers.isEmpty()) {
            if (hasRecentLocationThisRequest) showRecentLocationMessage() else showLocationUnavailable()
            return
        }
        if (recentLocation == null) FragmentMapPickerBinding.bind(requireView()).instructions.setText(R.string.map_location_fetching)
        requestLocationFromProvider(manager, providers, 0, sequence, map)
    }

    @Suppress("MissingPermission")
    private fun requestLocationFromProvider(
        manager: LocationManager,
        providers: List<String>,
        providerIndex: Int,
        sequence: Int,
        map: GoogleMap,
    ) {
        if (sequence != locationRequestSequence || view == null) return
        if (providerIndex >= providers.size) {
            if (hasRecentLocationThisRequest) showRecentLocationMessage() else showLocationUnavailable()
            return
        }
        val provider = providers[providerIndex]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                manager.getCurrentLocation(provider, null, requireContext().mainExecutor) { location ->
                    if (sequence != locationRequestSequence || view == null) return@getCurrentLocation
                    if (location != null && isRecentAccurateLocation(location)) {
                        if (lastAppliedLocation == null || isBetterLocation(location, lastAppliedLocation!!)) {
                            hasRecentLocationThisRequest = true
                            setCurrentLocation(map, location)
                        } else showRecentLocationMessage()
                    } else {
                        requestLocationFromProvider(manager, providers, providerIndex + 1, sequence, map)
                    }
                }
            }.onFailure {
                requestLocationFromProvider(manager, providers, providerIndex + 1, sequence, map)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (sequence != locationRequestSequence) return
                    cancelLegacyLocationRequest(manager)
                    if (isRecentAccurateLocation(location)) {
                        if (lastAppliedLocation == null || isBetterLocation(location, lastAppliedLocation!!)) {
                            hasRecentLocationThisRequest = true
                            setCurrentLocation(map, location)
                        } else showRecentLocationMessage()
                    } else requestLocationFromProvider(manager, providers, providerIndex + 1, sequence, map)
                }
                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) {
                    if (sequence != locationRequestSequence) return
                    cancelLegacyLocationRequest(manager)
                    requestLocationFromProvider(manager, providers, providerIndex + 1, sequence, map)
                }
            }
            locationListener = listener
            locationTimeout = Runnable {
                cancelLegacyLocationRequest(manager)
                requestLocationFromProvider(manager, providers, providerIndex + 1, sequence, map)
            }.also { locationHandler.postDelayed(it, 12_000L) }
            runCatching { manager.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
                .onFailure {
                    cancelLegacyLocationRequest(manager)
                    requestLocationFromProvider(manager, providers, providerIndex + 1, sequence, map)
                }
        }
    }

    private fun cancelLegacyLocationRequest(manager: LocationManager? = null) {
        locationTimeout?.let(locationHandler::removeCallbacks)
        locationTimeout = null
        val listener = locationListener
        locationListener = null
        if (listener != null) {
            val activeManager = manager ?: (context?.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)
            if (activeManager != null) runCatching { activeManager.removeUpdates(listener) }
        }
    }

    private fun isRecentAccurateLocation(location: Location): Boolean {
        val ageMs = (System.currentTimeMillis() - location.time).coerceAtLeast(0L)
        return ageMs <= 120_000L && location.accuracy <= 1_500f
    }

    private fun isFastCachedLocation(location: Location): Boolean =
        isRecentAccurateLocation(location) && locationAgeMs(location) <= 60_000L && !isMockLocation(location)

    @Suppress("DEPRECATION")
    private fun isMockLocation(location: Location): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) location.isMock else location.isFromMockProvider

    private fun isBetterLocation(candidate: Location, current: Location): Boolean {
        val accuracyGain = current.accuracy - candidate.accuracy
        return accuracyGain > 25f || (locationAgeMs(candidate) + 10_000L < locationAgeMs(current))
    }

    private fun locationAgeMs(location: Location): Long =
        (System.currentTimeMillis() - location.time).coerceAtLeast(0L)

    private fun setCurrentLocation(map: GoogleMap, location: Location) {
        if (view == null) return
        val point = LatLng(location.latitude, location.longitude)
        lastAppliedLocation = location
        selected = point
        selectedAddress = null
        userMovedMap = false
        FragmentMapPickerBinding.bind(requireView()).instructions.setText(R.string.map_pan_instructions)
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 17f))
        val binding = FragmentMapPickerBinding.bind(requireView())
        renderSelected(binding)
        lookupAddress(point)
    }

    private fun showLocationUnavailable() {
        if (isAdded && view != null) {
            FragmentMapPickerBinding.bind(requireView()).instructions
                .setText(R.string.map_location_not_found)
        }
    }

    private fun showRecentLocationMessage() {
        if (isAdded && view != null) {
            FragmentMapPickerBinding.bind(requireView()).instructions
                .setText(R.string.map_location_recently_used)
        }
    }

    private fun renderSelected(binding: FragmentMapPickerBinding) {
        val point = selected
        binding.usePinButton.isEnabled = point != null
        binding.selectedCoordinates.text = if (point == null) {
            getString(R.string.no_map_pin_selected)
        } else {
            getString(R.string.delivery_point_label, selectedAddress ?: getString(R.string.map_address_lookup))
        }
    }

    private fun lookupAddress(point: LatLng) {
        val sequence = ++addressLookupSequence
        selectedAddress = null
        if (view != null) renderSelected(FragmentMapPickerBinding.bind(requireView()))
        val geocoder = Geocoder(requireContext(), Locale.getDefault())
        viewLifecycleOwner.lifecycleScope.launch {
            val address = withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching {
                    geocoder.getFromLocation(point.latitude, point.longitude, 1)?.firstOrNull()?.let { result ->
                        result.getAddressLine(0)?.takeIf(String::isNotBlank)
                            ?: listOf(result.thoroughfare, result.subLocality, result.locality, result.adminArea, result.postalCode)
                                .filterNotNull().filter(String::isNotBlank).distinct().joinToString(", ")
                    }
                }.getOrNull()
            }
            if (sequence != addressLookupSequence || view == null) return@launch
            selectedAddress = address?.takeIf(String::isNotBlank) ?: getString(R.string.map_address_unavailable)
            renderSelected(FragmentMapPickerBinding.bind(requireView()))
        }
    }

    override fun onDestroyView() {
        googleMap = null
        userMovedMap = false
        addressLookupSequence++
        locationRequestSequence++
        cancelLegacyLocationRequest()
        super.onDestroyView()
    }

    companion object {
        const val ARG_LATITUDE = "initialLatitude"
        const val ARG_LONGITUDE = "initialLongitude"
        const val ARG_OPEN_EDITOR = "openAddressEditorAfterConfirm"
        const val RESULT_PIN = "selectedMapPin"
        const val RESULT_LATITUDE = "latitude"
        const val RESULT_LONGITUDE = "longitude"
        private val DEFAULT_LOCATION = LatLng(28.6139, 77.2090)
    }
}
