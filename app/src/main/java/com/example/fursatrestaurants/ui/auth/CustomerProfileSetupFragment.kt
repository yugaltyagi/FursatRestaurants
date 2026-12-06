package com.example.fursatrestaurants.ui.auth

import android.app.Application
import android.app.DatePickerDialog
import android.location.Geocoder
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.core.os.bundleOf
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.databinding.FragmentCustomerProfileSetupBinding
import com.example.fursatrestaurants.ui.address.MapPickerFragment
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.openRole
import com.example.fursatrestaurants.ui.common.snack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class CustomerProfileSetupFragment : Fragment(R.layout.fragment_customer_profile_setup) {
    private val viewModel: CustomerProfileSetupViewModel by viewModels()
    private var selectedLatitude: Double? = null
    private var selectedLongitude: Double? = null
    private val geocodeSequence = AtomicInteger()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCustomerProfileSetupBinding.bind(view)
        val signedIn = viewModel.currentProfile()
        val phoneSignup = signedIn?.phone?.isNotBlank() == true
        if (phoneSignup) {
            binding.phoneLayout.visibility = View.GONE
            binding.emailLayout.visibility = View.VISIBLE
            binding.emailInput.setText(signedIn?.email.orEmpty())
        } else {
            binding.phoneLayout.visibility = View.VISIBLE
            binding.emailLayout.visibility = View.GONE
            binding.phoneInput.setText(signedIn?.phone.orEmpty())
        }
        viewModel.draft()?.let { draft ->
            binding.nameInput.setText(draft.name)
            binding.phoneInput.setText(draft.phone)
            binding.emailInput.setText(draft.email)
            binding.dateOfBirthInput.setText(draft.dateOfBirth)
            binding.cityInput.setText(draft.city)
            binding.stateInput.setText(draft.state)
            binding.areaInput.setText(draft.area)
            binding.postalCodeInput.setText(draft.postalCode)
            binding.streetInput.setText(draft.street)
            binding.buildingInput.setText(draft.building)
            selectedLatitude = draft.latitude
            selectedLongitude = draft.longitude
            updatePinSummary(binding)
        }
        binding.selectPinButton.setOnClickListener {
            viewModel.saveDraft(readDraft(binding))
            findNavController().navigate(
                R.id.mapPickerFragment,
                bundleOf(
                    MapPickerFragment.ARG_LATITUDE to selectedLatitude?.toString().orEmpty(),
                    MapPickerFragment.ARG_LONGITUDE to selectedLongitude?.toString().orEmpty(),
                ),
            )
        }
        findNavController().currentBackStackEntry?.savedStateHandle
            ?.getLiveData<Bundle>(MapPickerFragment.RESULT_PIN)
            ?.observe(viewLifecycleOwner) { result ->
                result ?: return@observe
                selectedLatitude = result.getDouble(MapPickerFragment.RESULT_LATITUDE)
                selectedLongitude = result.getDouble(MapPickerFragment.RESULT_LONGITUDE)
                viewModel.saveDraft(readDraft(binding).copy(latitude = selectedLatitude, longitude = selectedLongitude))
                updatePinSummary(binding)
                reverseGeocode(binding, selectedLatitude!!, selectedLongitude!!)
                findNavController().currentBackStackEntry?.savedStateHandle?.set(MapPickerFragment.RESULT_PIN, null)
            }
        binding.dateOfBirthInput.setOnClickListener {
            val today = Calendar.getInstance()
            DatePickerDialog(
                requireContext(),
                { _, year, month, day -> binding.dateOfBirthInput.setText(String.format(Locale.US, "%02d/%02d/%04d", day, month + 1, year)) },
                today.get(Calendar.YEAR) - 18,
                today.get(Calendar.MONTH),
                today.get(Calendar.DAY_OF_MONTH),
            ).apply { datePicker.maxDate = today.timeInMillis }.show()
        }
        binding.continueButton.setOnClickListener {
            val name = binding.nameInput.text?.toString().orEmpty()
            val phone = binding.phoneInput.text?.toString().orEmpty()
            val email = binding.emailInput.text?.toString().orEmpty()
            val dob = binding.dateOfBirthInput.text?.toString().orEmpty()
            val city = binding.cityInput.text?.toString().orEmpty()
            val state = binding.stateInput.text?.toString().orEmpty()
            val area = binding.areaInput.text?.toString().orEmpty()
            val postalCode = binding.postalCodeInput.text?.toString().orEmpty()
            val street = binding.streetInput.text?.toString().orEmpty()
            val apartment = binding.buildingInput.text?.toString().orEmpty()
            binding.nameLayout.error = if (name.trim().length >= 2) null else getString(R.string.error_name)
            binding.phoneLayout.error = if (phoneSignup || phone.filter { it.isDigit() }.length == 10) null else getString(R.string.error_phone)
            binding.emailLayout.error = if (!phoneSignup || android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) null else "Enter a valid email address"
            binding.dateOfBirthLayout.error = if (Regex("\\d{2}/\\d{2}/\\d{4}").matches(dob)) null else "Choose your date of birth"
            binding.cityLayout.error = null
            binding.stateLayout.error = null
            binding.areaLayout.error = null
            binding.streetLayout.error = null
            if (selectedLatitude == null || selectedLongitude == null) {
                snack("Select your delivery location on the map")
                return@setOnClickListener
            }
            if (binding.nameLayout.error != null || binding.phoneLayout.error != null || binding.emailLayout.error != null || binding.dateOfBirthLayout.error != null ||
                binding.cityLayout.error != null || binding.stateLayout.error != null || binding.areaLayout.error != null || binding.streetLayout.error != null
            ) return@setOnClickListener
            viewModel.save(name, phone, email, dob, DeliveryAddress(
                id = UUID.randomUUID().toString(),
                label = getString(R.string.address_home),
                recipientName = name.trim(),
                phone = phone,
                streetAddress = street.trim(),
                apartment = apartment.trim(),
                area = area.trim(),
                postalCode = postalCode.trim(),
                city = city.trim(),
                state = state.trim(),
                latitude = selectedLatitude,
                longitude = selectedLongitude,
                isDefault = true,
            ))
        }
        collectStarted {
            launch {
                viewModel.loading.collect { binding.continueButton.isEnabled = !it }
            }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        ProfileSetupEvent.Saved -> openRole(com.example.fursatrestaurants.data.model.UserRole.CUSTOMER)
                        is ProfileSetupEvent.Failed -> snack(event.message)
                    }
                }
            }
        }
    }

    private fun readDraft(binding: FragmentCustomerProfileSetupBinding) = ProfileSetupDraft(
        name = binding.nameInput.text?.toString().orEmpty(),
        phone = binding.phoneInput.text?.toString().orEmpty(),
        email = binding.emailInput.text?.toString().orEmpty(),
        dateOfBirth = binding.dateOfBirthInput.text?.toString().orEmpty(),
        city = binding.cityInput.text?.toString().orEmpty(),
        state = binding.stateInput.text?.toString().orEmpty(),
        area = binding.areaInput.text?.toString().orEmpty(),
        postalCode = binding.postalCodeInput.text?.toString().orEmpty(),
        street = binding.streetInput.text?.toString().orEmpty(),
        building = binding.buildingInput.text?.toString().orEmpty(),
        latitude = selectedLatitude,
        longitude = selectedLongitude,
    )

    private fun updatePinSummary(binding: FragmentCustomerProfileSetupBinding) {
        val address = listOf(
            binding.streetInput.text?.toString().orEmpty(),
            binding.buildingInput.text?.toString().orEmpty(),
            binding.areaInput.text?.toString().orEmpty(),
            binding.cityInput.text?.toString().orEmpty(),
            binding.stateInput.text?.toString().orEmpty(),
            binding.postalCodeInput.text?.toString().orEmpty(),
        ).map(String::trim).filter(String::isNotEmpty).distinct().joinToString(", ")
        binding.selectedPinSummary.text = when {
            address.isNotBlank() -> address
            selectedLatitude != null && selectedLongitude != null -> "Map pin selected (${String.format(Locale.US, "%.5f", selectedLatitude)}, ${String.format(Locale.US, "%.5f", selectedLongitude)})"
            else -> "Choose your delivery location on the map"
        }
    }

    private fun reverseGeocode(binding: FragmentCustomerProfileSetupBinding, latitude: Double, longitude: Double) {
        val sequence = geocodeSequence.incrementAndGet()
        val geocoder = Geocoder(requireContext(), Locale.getDefault())
        viewLifecycleOwner.lifecycleScope.launch {
            @Suppress("DEPRECATION")
            val place = withContext(Dispatchers.IO) {
                runCatching { geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull() }.getOrNull()
            }
            if (sequence != geocodeSequence.get() || view == null || place == null) return@launch
            val city = place.locality ?: place.subAdminArea.orEmpty()
            val state = place.adminArea.orEmpty()
            val area = place.subLocality ?: place.subAdminArea.orEmpty()
            val postalCode = place.postalCode.orEmpty()
            if (city.isNotBlank()) binding.cityInput.setText(city)
            if (state.isNotBlank()) binding.stateInput.setText(state)
            if (area.isNotBlank()) binding.areaInput.setText(area)
            if (postalCode.isNotBlank()) binding.postalCodeInput.setText(postalCode)
            viewModel.saveDraft(readDraft(binding))
            updatePinSummary(binding)
        }
    }
}

sealed interface ProfileSetupEvent {
    data object Saved : ProfileSetupEvent
    data class Failed(val message: String) : ProfileSetupEvent
}

data class ProfileSetupDraft(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val dateOfBirth: String = "",
    val city: String = "",
    val state: String = "",
    val area: String = "",
    val postalCode: String = "",
    val street: String = "",
    val building: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
)

class CustomerProfileSetupViewModel(app: Application, private val savedState: SavedStateHandle) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _events = MutableSharedFlow<ProfileSetupEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun saveDraft(draft: ProfileSetupDraft) {
        savedState["setupDraft"] = true
        savedState["draftName"] = draft.name
        savedState["draftPhone"] = draft.phone
        savedState["draftEmail"] = draft.email
        savedState["draftDob"] = draft.dateOfBirth
        savedState["draftCity"] = draft.city
        savedState["draftState"] = draft.state
        savedState["draftArea"] = draft.area
        savedState["draftPostal"] = draft.postalCode
        savedState["draftStreet"] = draft.street
        savedState["draftBuilding"] = draft.building
        savedState["draftLatitude"] = draft.latitude
        savedState["draftLongitude"] = draft.longitude
    }

    fun draft(): ProfileSetupDraft? {
        if (savedState.get<Boolean>("setupDraft") != true) return null
        return ProfileSetupDraft(
            name = savedState["draftName"] ?: "",
            phone = savedState["draftPhone"] ?: "",
            email = savedState["draftEmail"] ?: "",
            dateOfBirth = savedState["draftDob"] ?: "",
            city = savedState["draftCity"] ?: "",
            state = savedState["draftState"] ?: "",
            area = savedState["draftArea"] ?: "",
            postalCode = savedState["draftPostal"] ?: "",
            street = savedState["draftStreet"] ?: "",
            building = savedState["draftBuilding"] ?: "",
            latitude = savedState.get<Double>("draftLatitude"),
            longitude = savedState.get<Double>("draftLongitude"),
        )
    }

    fun currentProfile() = auth.current()

    fun save(name: String, phone: String, email: String, dob: String, address: DeliveryAddress) {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            val result = auth.completeCustomerProfile(name, phone, email, dob, address)
            _loading.value = false
            result.onSuccess { _events.emit(ProfileSetupEvent.Saved) }
                .onFailure { _events.emit(ProfileSetupEvent.Failed(it.message ?: "Could not save your profile")) }
        }
    }
}
