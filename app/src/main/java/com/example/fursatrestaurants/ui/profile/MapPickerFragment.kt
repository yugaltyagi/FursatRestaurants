package com.example.fursatrestaurants.ui.address

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.databinding.FragmentMapPickerBinding
import com.example.fursatrestaurants.ui.common.back
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng

class MapPickerFragment : Fragment(R.layout.fragment_map_picker) {
    private var googleMap: GoogleMap? = null
    private var selected: LatLng? = null
    private var hasSavedPoint = false
    private var userMovedMap = false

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
        }
        map.setOnCameraIdleListener {
            if (userMovedMap) {
                selected = map.cameraPosition.target
                renderSelected(binding)
            }
            userMovedMap = false
        }
        val start = selected ?: DEFAULT_LOCATION
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(start, if (selected == null) 15f else 17f))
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
        val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> manager.getProviders(true).firstOrNull()
        }
        if (provider == null) {
            showLocationUnavailable()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                manager.getCurrentLocation(provider, null, requireContext().mainExecutor) { location ->
                    if (location != null) setCurrentLocation(map, location) else showLocationUnavailable()
                }
            }.onFailure { showLocationUnavailable() }
        } else {
            val location = manager.getProviders(true)
                .mapNotNull { name -> runCatching { manager.getLastKnownLocation(name) }.getOrNull() }
                .minByOrNull { it.accuracy }
            if (location != null) setCurrentLocation(map, location) else showLocationUnavailable()
        }
    }

    private fun setCurrentLocation(map: GoogleMap, location: Location) {
        if (view == null) return
        val point = LatLng(location.latitude, location.longitude)
        selected = point
        userMovedMap = false
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 17f))
        renderSelected(FragmentMapPickerBinding.bind(requireView()))
    }

    private fun showLocationUnavailable() {
        if (isAdded && view != null) {
            FragmentMapPickerBinding.bind(requireView()).instructions
                .setText(R.string.map_location_not_found)
        }
    }

    private fun renderSelected(binding: FragmentMapPickerBinding) {
        val point = selected
        binding.usePinButton.isEnabled = point != null
        binding.selectedCoordinates.text = if (point == null) {
            getString(R.string.no_map_pin_selected)
        } else {
            getString(R.string.map_pin_selected, point.latitude, point.longitude)
        }
    }

    override fun onDestroyView() {
        googleMap = null
        userMovedMap = false
        super.onDestroyView()
    }

    companion object {
        const val ARG_LATITUDE = "initialLatitude"
        const val ARG_LONGITUDE = "initialLongitude"
        const val RESULT_PIN = "selectedMapPin"
        const val RESULT_LATITUDE = "latitude"
        const val RESULT_LONGITUDE = "longitude"
        private val DEFAULT_LOCATION = LatLng(28.6139, 77.2090)
    }
}
