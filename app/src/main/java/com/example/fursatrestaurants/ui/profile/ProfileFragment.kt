package com.example.fursatrestaurants.ui.profile

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentProfileBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.fursat
import com.example.fursatrestaurants.ui.common.goRoot
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Validators
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID

class ProfileFragment : Fragment(R.layout.fragment_profile) {
    private val viewModel: ProfileViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentProfileBinding.bind(view)
        val versionName = runCatching {
            requireContext().packageManager
                .getPackageInfo(requireContext().packageName, 0)
                .versionName
        }.getOrNull().orEmpty()
        binding.displayVersion.text = getString(R.string.app_version, versionName)
        binding.backHomeButton.setOnClickListener {
            if (!findNavController().popBackStack(R.id.homeFragment, false)) {
                findNavController().navigate(R.id.homeFragment)
            }
        }
        binding.ordersCard.setOnClickListener {
            findNavController().navigate(R.id.ordersFragment)
        }
        binding.helpCard.setOnClickListener {
            findNavController().navigate(R.id.helpSupportFragment)
        }
        binding.appearanceCard.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.appearance_light)
                .setMessage(R.string.appearance_body)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        binding.addressBookRow.setOnClickListener { findNavController().navigate(R.id.addressBookFragment) }
        binding.personalDetailsRow.setOnClickListener { showPersonalDetails() }
        binding.editProfileButton.setOnClickListener { showPersonalDetails() }
        binding.paymentSettingsRow.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.payment_settings)
                .setMessage(R.string.payment_settings_body)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
        binding.shareRow.setOnClickListener {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, getString(R.string.share_app_message))
            }
            startActivity(Intent.createChooser(share, getString(R.string.share_app)))
        }
        binding.aboutRow.setOnClickListener { showInfo(R.string.about_us, R.string.about_us_body) }
        binding.privacyRow.setOnClickListener { showInfo(R.string.account_privacy, R.string.privacy_body) }
        binding.notificationsRow.setOnClickListener { openNotificationSettings() }
        binding.logoutButton.setOnClickListener {
            confirm(getString(R.string.logout_title), getString(R.string.logout_message), getString(R.string.logout)) {
                fursat().auth.logout()
                goRoot(R.id.otpFragment)
            }
        }

        collectStarted {
            launch {
                viewModel.user.collect { user ->
                    if (user == null) return@collect
                    binding.avatar.text = user.name.firstOrNull()?.uppercase() ?: "F"
                    binding.displayName.text = user.name
                    binding.displayEmail.text = user.phone.takeIf(String::isNotBlank)?.let {
                        if (it.startsWith("+")) it else "+91 $it"
                    }
                        ?: user.email
                }
            }
            launch { viewModel.events.collect(::snack) }
        }
    }

    private fun showInfo(title: Int, body: Int) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
        runCatching { startActivity(intent) }
            .onFailure { snack(getString(R.string.notification_settings_unavailable)) }
    }

    private fun showAddressBook() {
        val user = viewModel.currentUser() ?: return
        val addresses = user.savedAddresses.ifEmpty {
            user.address.takeIf(String::isNotBlank)?.let {
                listOf(DeliveryAddress("legacy-home", getString(R.string.address_home), user.name, user.phone, it, isDefault = true))
            }.orEmpty()
        }
        val options = listOf(getString(R.string.add_address)) + addresses.map { address ->
            buildString {
                append(address.label)
                if (address.isDefault) append(" · ").append(getString(R.string.default_address))
                append("\n").append(address.formattedAddress)
            }
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.address_book)
            .setItems(options.toTypedArray()) { _, which ->
                if (which == 0) showAddressEditor(null, addresses)
                else showAddressEditor(addresses[which - 1], addresses)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showAddressEditor(existing: DeliveryAddress?, currentAddresses: List<DeliveryAddress>) {
        val content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_delivery_address, null)
        val name = content.findViewById<EditText>(R.id.recipientNameInput)
        val phone = content.findViewById<EditText>(R.id.recipientPhoneInput)
        val street = content.findViewById<EditText>(R.id.streetAddressInput)
        val area = content.findViewById<EditText>(R.id.areaInput)
        val apartment = content.findViewById<EditText>(R.id.apartmentInput)
        val postalCode = content.findViewById<EditText>(R.id.postalCodeInput)
        val city = content.findViewById<EditText>(R.id.cityInput)
        val instructions = content.findViewById<EditText>(R.id.instructionsInput)
        val mapsLink = content.findViewById<EditText>(R.id.mapsLinkInput)
        val labels = content.findViewById<MaterialButtonToggleGroup>(R.id.addressLabels)
        val makeDefault = content.findViewById<CheckBox>(R.id.defaultAddressCheck)
        val user = viewModel.currentUser()
        name.setText(existing?.recipientName ?: user?.name.orEmpty())
        phone.setText(existing?.phone ?: user?.phone.orEmpty())
        street.setText(existing?.streetAddress.orEmpty())
        area.setText(existing?.area.orEmpty())
        apartment.setText(existing?.apartment.orEmpty())
        postalCode.setText(existing?.postalCode.orEmpty())
        city.setText(existing?.city.orEmpty())
        instructions.setText(existing?.instructions.orEmpty())
        mapsLink.setText(existing?.mapsLink.orEmpty())
        labels.check(when (existing?.label ?: getString(R.string.address_home)) {
            getString(R.string.address_work) -> R.id.workLabel
            getString(R.string.address_pg) -> R.id.pgLabel
            getString(R.string.address_chill_spot) -> R.id.chillSpotLabel
            getString(R.string.address_gym) -> R.id.gymLabel
            else -> R.id.homeLabel
        })
        makeDefault.isChecked = existing?.isDefault ?: currentAddresses.isEmpty()
        val self = existing == null || (user != null && existing.recipientName == user.name && existing.phone == user.phone)
        val recipientChoice = content.findViewById<android.widget.RadioGroup>(R.id.recipientChoice)
        recipientChoice.check(if (self) R.id.recipientMyself else R.id.recipientSomeoneElse)
        recipientChoice.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.recipientMyself) {
                name.setText(user?.name.orEmpty())
                phone.setText(user?.phone.orEmpty())
            } else if (existing == null || self) {
                name.text = null
                phone.text = null
            }
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (existing == null) R.string.add_address else R.string.edit_delivery_address)
            .setView(content)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save_address, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val address = DeliveryAddress(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    label = when (labels.checkedButtonId) {
                        R.id.workLabel -> getString(R.string.address_work)
                        R.id.pgLabel -> getString(R.string.address_pg)
                        R.id.chillSpotLabel -> getString(R.string.address_chill_spot)
                        R.id.gymLabel -> getString(R.string.address_gym)
                        else -> getString(R.string.address_home)
                    },
                    recipientName = name.text?.toString().orEmpty().trim(),
                    phone = phone.text?.toString().orEmpty().trim(),
                    streetAddress = street.text?.toString().orEmpty().trim(),
                    area = area.text?.toString().orEmpty().trim(),
                    apartment = apartment.text?.toString().orEmpty().trim(),
                    postalCode = postalCode.text?.toString().orEmpty().trim(),
                    city = city.text?.toString().orEmpty().trim(),
                    instructions = instructions.text?.toString().orEmpty().trim(),
                    mapsLink = mapsLink.text?.toString().orEmpty().trim(),
                    isDefault = makeDefault.isChecked,
                    latitude = existing?.latitude,
                    longitude = existing?.longitude,
                )
                when {
                    !Validators.isName(address.recipientName) -> name.error = getString(R.string.error_name)
                    !Validators.isPhone(address.phone) -> phone.error = getString(R.string.error_phone)
                    !Validators.isAddress(address.formattedAddress) -> street.error = getString(R.string.error_address)
                    else -> {
                        val next = (currentAddresses.filterNot { it.id == address.id } + address).map { saved ->
                            saved.copy(isDefault = if (address.isDefault) saved.id == address.id else saved.isDefault)
                        }
                        viewModel.saveAddresses(next)
                        dialog.dismiss()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showPersonalDetails() {
        val user = viewModel.currentUser() ?: return
        val input = EditText(requireContext()).apply {
            hint = getString(R.string.full_name)
            setText(user.name)
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        }
        val wrapper = TextInputLayout(requireContext()).apply {
            hint = getString(R.string.full_name)
            addView(input)
            setPadding(20, 12, 20, 0)
        }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_personal_details)
            .setMessage(getString(R.string.phone_read_only, user.phone.takeIf { it.startsWith("+") } ?: "+91 ${user.phone}"))
            .setView(wrapper)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val name = input.text?.toString().orEmpty().trim()
                wrapper.error = if (Validators.isName(name)) null else getString(R.string.error_name)
                if (wrapper.error != null) return@setOnClickListener
                viewModel.saveName(name)
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}

class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    val user = auth.session.map { (it as? Session.Ready)?.user }
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun currentUser() = auth.current()

    fun saveName(name: String) {
        viewModelScope.launch {
            val current = auth.current() ?: return@launch
            auth.updateProfile(name, current.phone, current.address)
                .onFailure { _events.emit(it.message ?: "Could not save your profile") }
        }
    }

    fun saveAddresses(addresses: List<DeliveryAddress>) {
        viewModelScope.launch {
            auth.saveDeliveryAddresses(addresses)
                .onFailure { _events.emit(it.message ?: "Could not save this address") }
        }
    }
}
