package com.example.fursatrestaurants.ui.address

import android.app.Application
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioGroup
import androidx.core.os.bundleOf
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentAddressEditorBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Validators
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.Handler
import java.util.Locale
import java.util.UUID

class AddressEditorFragment : Fragment(R.layout.fragment_address_editor) {
    private val viewModel: AddressEditorViewModel by viewModels()
    private var addressId = ""
    private var addresses = emptyList<DeliveryAddress>()
    private var selectedLatitude: Double? = null
    private var selectedLongitude: Double? = null
    private var pinLookupSequence = 0
    private var locationManager: LocationManager? = null
    private var locationListener: LocationListener? = null
    private var locationFetching = false
    private val locationHandler = Handler(Looper.getMainLooper())
    private var locationTimeout: Runnable? = null
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            captureCurrentLocation()
        } else if (isAdded) {
            snack(getString(R.string.location_permission_needed))
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAddressEditorBinding.bind(view)
        addressId = requireArguments().getString(ARG_ADDRESS_ID).orEmpty()
        binding.toolbar.back(getString(R.string.add_address_details))
        val user = viewModel.currentUser()
        addresses = user?.savedAddresses.orEmpty()
        val existing = addresses.firstOrNull { it.id == addressId }
            ?: user?.address?.takeIf { addressId == LEGACY_ADDRESS_ID }?.let { legacy ->
                DeliveryAddress(LEGACY_ADDRESS_ID, getString(R.string.address_home), user.name, user.phone, legacy, isDefault = true)
            }
        existing?.let { populate(binding, it, user?.name, user?.phone) }
            ?: populate(binding, null, user?.name, user?.phone)
        if (existing == null) {
            val latitude = requireArguments().getString(ARG_LATITUDE)?.toDoubleOrNull()
            val longitude = requireArguments().getString(ARG_LONGITUDE)?.toDoubleOrNull()
            if (latitude != null && longitude != null) {
                selectedLatitude = latitude
                selectedLongitude = longitude
                updatePinStatus(binding)
                reverseGeocode(binding, latitude, longitude)
            }
        }
        binding.toolbar.title = getString(if (existing == null) R.string.add_address_details else R.string.edit_delivery_address)

        binding.pinOnMapButton.setOnClickListener {
            findNavController().navigate(
                R.id.mapPickerFragment,
                bundleOf(
                    MapPickerFragment.ARG_LATITUDE to selectedLatitude?.toString().orEmpty(),
                    MapPickerFragment.ARG_LONGITUDE to selectedLongitude?.toString().orEmpty(),
                ),
            )
        }
        binding.currentLocationButton.setOnClickListener {
            val permitted = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (permitted) captureCurrentLocation()
            else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        findNavController().currentBackStackEntry?.savedStateHandle
            ?.getLiveData<Bundle>(MapPickerFragment.RESULT_PIN)
            ?.observe(viewLifecycleOwner) { result ->
                result ?: return@observe
                val latitude = result.getDouble(MapPickerFragment.RESULT_LATITUDE)
                val longitude = result.getDouble(MapPickerFragment.RESULT_LONGITUDE)
                selectedLatitude = latitude
                selectedLongitude = longitude
                clearGeocodedAddress(binding)
                updatePinStatus(binding)
                reverseGeocode(binding, latitude, longitude)
                findNavController().currentBackStackEntry?.savedStateHandle?.set(MapPickerFragment.RESULT_PIN, null)
            }
        binding.saveAddressButton.setOnClickListener {
            val address = readAddress(binding, existing)
            val mapsLinkLayout = binding.root.findViewById<TextInputLayout>(R.id.mapsLinkLayout)
            binding.cityLayout.error = null
            binding.stateLayout.error = null
            when {
                address.streetAddress.isBlank() -> binding.streetAddressInput.error = getString(R.string.required_field)
                selectedLatitude == null || selectedLongitude == null -> snack(getString(R.string.map_pin_required))
                else -> {
                    mapsLinkLayout.error = null
                    val updated = (addresses.filterNot { it.id == address.id } + address).map { saved ->
                        saved.copy(isDefault = if (address.isDefault) saved.id == address.id else saved.isDefault)
                    }
                    binding.saveAddressButton.isEnabled = false
                    viewModel.saveAddresses(updated, address.id)
                }
            }
        }

        collectStarted {
            launch {
                viewModel.events.collect { event ->
                    binding.saveAddressButton.isEnabled = true
                    when (event) {
                        is AddressEditorEvent.Saved -> {
                            selectedAddressIdResult(event.addressId)
                            findNavController().navigateUp()
                        }
                        is AddressEditorEvent.Failed -> snack(event.message)
                    }
                }
            }
        }
    }

    private fun populate(
        binding: FragmentAddressEditorBinding,
        address: DeliveryAddress?,
        userName: String?,
        userPhone: String?,
    ) {
        val user = viewModel.currentUser()
        binding.recipientNameInput.setText(address?.recipientName ?: userName.orEmpty())
        binding.recipientPhoneInput.setText(address?.phone ?: userPhone.orEmpty())
        binding.streetAddressInput.setText(address?.streetAddress.orEmpty())
        binding.areaInput.setText(address?.area.orEmpty())
        binding.cityInput.setText(address?.city.orEmpty())
        binding.stateInput.setText(address?.state.orEmpty())
        binding.apartmentInput.setText(address?.apartment.orEmpty())
        binding.postalCodeInput.setText(address?.postalCode.orEmpty())
        binding.instructionsInput.setText(address?.instructions.orEmpty())
        binding.mapsLinkInput.setText(address?.mapsLink.orEmpty())
        val standardLabels = setOf(
            getString(R.string.address_home), getString(R.string.address_work), getString(R.string.address_pg),
            getString(R.string.address_chill_spot), getString(R.string.address_gym),
        )
        binding.customLabelInput.setText(address?.label?.takeUnless { it in standardLabels }.orEmpty())
        binding.defaultAddressCheck.isChecked = address?.isDefault ?: user?.savedAddresses.isNullOrEmpty()
        selectedLatitude = address?.latitude
        selectedLongitude = address?.longitude
        binding.addressLabels.check(when (address?.label ?: getString(R.string.address_home)) {
            getString(R.string.address_work) -> R.id.workLabel
            getString(R.string.address_pg) -> R.id.pgLabel
            getString(R.string.address_chill_spot) -> R.id.chillSpotLabel
            getString(R.string.address_gym) -> R.id.gymLabel
            else -> R.id.homeLabel
        })
        val isSelf = address == null || (address.recipientName == userName && address.phone == userPhone)
        binding.recipientChoice.check(if (isSelf) R.id.recipientMyself else R.id.recipientSomeoneElse)
        binding.recipientChoice.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.recipientMyself) {
                binding.recipientNameInput.setText(userName.orEmpty())
                binding.recipientPhoneInput.setText(userPhone.orEmpty())
            } else if (address == null || isSelf) {
                binding.recipientNameInput.text = null
                binding.recipientPhoneInput.text = null
            }
        }
        updatePinStatus(binding)
    }

    private fun readAddress(binding: FragmentAddressEditorBinding, existing: DeliveryAddress?): DeliveryAddress {
        val labels = binding.addressLabels
        return DeliveryAddress(
            id = existing?.id ?: UUID.randomUUID().toString(),
            label = binding.customLabelInput.text?.toString().orEmpty().trim().ifBlank { when (labels.checkedButtonId) {
                R.id.workLabel -> getString(R.string.address_work)
                R.id.pgLabel -> getString(R.string.address_pg)
                R.id.chillSpotLabel -> getString(R.string.address_chill_spot)
                R.id.gymLabel -> getString(R.string.address_gym)
                else -> getString(R.string.address_home)
            } },
            recipientName = binding.recipientNameInput.text?.toString().orEmpty().trim(),
            phone = binding.recipientPhoneInput.text?.toString().orEmpty().trim(),
            streetAddress = binding.streetAddressInput.text?.toString().orEmpty().trim(),
            area = binding.areaInput.text?.toString().orEmpty().trim(),
            apartment = binding.apartmentInput.text?.toString().orEmpty().trim(),
            postalCode = binding.postalCodeInput.text?.toString().orEmpty().trim(),
            city = binding.cityInput.text?.toString().orEmpty().trim(),
            state = binding.stateInput.text?.toString().orEmpty().trim(),
            instructions = binding.instructionsInput.text?.toString().orEmpty().trim(),
            mapsLink = binding.mapsLinkInput.text?.toString().orEmpty().trim(),
            isDefault = binding.defaultAddressCheck.isChecked,
            latitude = selectedLatitude,
            longitude = selectedLongitude,
        )
    }

    private fun updatePinStatus(binding: FragmentAddressEditorBinding) {
        val addressSummary = listOf(
            binding.streetAddressInput.text?.toString().orEmpty(),
            binding.apartmentInput.text?.toString().orEmpty(),
            binding.areaInput.text?.toString().orEmpty(),
            binding.cityInput.text?.toString().orEmpty(),
            binding.stateInput.text?.toString().orEmpty(),
            binding.postalCodeInput.text?.toString().orEmpty(),
        ).map(String::trim).filter(String::isNotEmpty).distinct().joinToString(", ")
        binding.pinStatus.text = when {
            addressSummary.isNotBlank() -> addressSummary
            selectedLatitude != null && selectedLongitude != null -> getString(R.string.delivery_point_selected)
            else -> getString(R.string.no_map_pin_selected)
        }
    }

    private fun clearGeocodedAddress(binding: FragmentAddressEditorBinding) {
        binding.areaInput.text = null
        binding.cityInput.text = null
        binding.stateInput.text = null
        binding.postalCodeInput.text = null
    }

    @Suppress("MissingPermission")
    private fun captureCurrentLocation() {
        if (!isAdded || locationFetching) return
        locationFetching = true
        val binding = FragmentAddressEditorBinding.bind(requireView())
        binding.currentLocationButton.isEnabled = false
        binding.pinStatus.setText(R.string.location_fetching)
        val manager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        locationManager = manager
        val provider = when {
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> manager.getProviders(true).firstOrNull()
        }
        if (provider == null) {
            finishLocationRequest(null)
            return
        }
        locationTimeout = Runnable { finishLocationRequest(null) }.also { locationHandler.postDelayed(it, 20_000L) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                manager.getCurrentLocation(provider, null, requireContext().mainExecutor) { location ->
                    finishLocationRequest(location)
                }
            }.onFailure { finishLocationRequest(null) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) = finishLocationRequest(location)
                @Deprecated("Deprecated in Android")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            locationListener = listener
            @Suppress("DEPRECATION")
            runCatching { manager.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
                .onFailure { finishLocationRequest(null) }
        }
    }

    private fun finishLocationRequest(location: Location?) {
        if (!locationFetching) return
        locationFetching = false
        locationTimeout?.let(locationHandler::removeCallbacks)
        locationTimeout = null
        locationListener?.let { listener -> runCatching { locationManager?.removeUpdates(listener) } }
        locationListener = null
        if (!isAdded || view == null) return
        val binding = FragmentAddressEditorBinding.bind(requireView())
        binding.currentLocationButton.isEnabled = true
        if (location == null) {
            binding.pinStatus.setText(R.string.location_not_found)
            return
        }
        selectedLatitude = location.latitude
        selectedLongitude = location.longitude
        updatePinStatus(binding)
        reverseGeocode(binding, location.latitude, location.longitude)
    }

    override fun onDestroyView() {
        locationFetching = false
        locationTimeout?.let(locationHandler::removeCallbacks)
        locationTimeout = null
        locationListener?.let { listener -> runCatching { locationManager?.removeUpdates(listener) } }
        locationListener = null
        locationManager = null
        super.onDestroyView()
    }

    private fun reverseGeocode(binding: FragmentAddressEditorBinding, latitude: Double, longitude: Double) {
        val sequence = ++pinLookupSequence
        val geocoder = Geocoder(requireContext(), Locale.getDefault())
        viewLifecycleOwner.lifecycleScope.launch {
            val place = withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull() }.getOrNull()
            }
            if (sequence != pinLookupSequence || view == null || place == null) return@launch
            binding.cityInput.setText(place.locality ?: place.subAdminArea.orEmpty())
            binding.stateInput.setText(place.adminArea.orEmpty())
            binding.areaInput.setText(place.subLocality ?: place.subAdminArea.orEmpty())
            binding.postalCodeInput.setText(place.postalCode.orEmpty())
            updatePinStatus(binding)
        }
    }

    private fun isGoogleMapsLink(value: String): Boolean {
        if (value.isBlank()) return true
        val uri = runCatching { Uri.parse(value) }.getOrNull() ?: return false
        return uri.scheme == "https" && uri.host in setOf("maps.app.goo.gl", "maps.google.com", "www.google.com", "google.com")
    }

    private fun selectedAddressIdResult(id: String) {
        findNavController().previousBackStackEntry?.savedStateHandle?.set(AddressBookFragment.RESULT_SAVED_ADDRESS_ID, id)
    }

    companion object {
        const val ARG_ADDRESS_ID = "addressId"
        const val ARG_LATITUDE = "confirmedLatitude"
        const val ARG_LONGITUDE = "confirmedLongitude"
        private const val LEGACY_ADDRESS_ID = "legacy-home-address"
    }
}

sealed interface AddressEditorEvent {
    data class Saved(val addressId: String) : AddressEditorEvent
    data class Failed(val message: String) : AddressEditorEvent
}

class AddressEditorViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    private val _events = MutableSharedFlow<AddressEditorEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()
    fun currentUser() = auth.current()

    fun saveAddresses(addresses: List<DeliveryAddress>, id: String) {
        viewModelScope.launch {
            auth.saveDeliveryAddresses(addresses)
                .onSuccess { _events.emit(AddressEditorEvent.Saved(id)) }
                .onFailure { _events.emit(AddressEditorEvent.Failed(it.message ?: "Could not save this address")) }
        }
    }
}
