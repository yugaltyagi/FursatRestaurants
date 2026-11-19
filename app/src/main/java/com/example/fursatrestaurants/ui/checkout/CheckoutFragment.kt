package com.example.fursatrestaurants.ui.checkout

import android.app.Application
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.content.ContextCompat
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.core.os.bundleOf
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.ui.address.AddressBookFragment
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
import java.util.UUID

class CheckoutFragment : Fragment(R.layout.fragment_checkout) {
    private val viewModel: CheckoutViewModel by viewModels()
    private var deliveryLatitude: Double? = null
    private var deliveryLongitude: Double? = null
    private var savedAddresses = emptyList<DeliveryAddress>()
    private var selectedAddressId: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCheckoutBinding.bind(view)
        binding.toolbar.back(getString(R.string.checkout))
        findNavController().currentBackStackEntry?.savedStateHandle
            ?.getLiveData<String>(AddressBookFragment.RESULT_ADDRESS_ID)
            ?.observe(viewLifecycleOwner) { addressId ->
                if (addressId.isNullOrBlank()) return@observe
                savedAddresses = viewModel.currentUser()?.savedAddresses.orEmpty()
                selectedAddressId = addressId
                renderSavedAddresses(binding)
                selectedAddress()?.let(::applySelectedAddressCoordinates)
                findNavController().currentBackStackEntry?.savedStateHandle?.remove<String>(AddressBookFragment.RESULT_ADDRESS_ID)
            }
        val user = viewModel.user
        savedAddresses = user?.let { profile ->
            profile.savedAddresses.ifEmpty {
                profile.address.takeIf(String::isNotBlank)?.let { legacyAddress ->
                    listOf(
                        DeliveryAddress(
                            id = LEGACY_ADDRESS_ID,
                            label = getString(R.string.address_home),
                            recipientName = profile.name,
                            phone = profile.phone,
                            streetAddress = legacyAddress,
                            isDefault = true,
                        ),
                    )
                }.orEmpty()
            }
        }.orEmpty()
        selectedAddressId = savedAddresses.firstOrNull { it.isDefault }?.id ?: savedAddresses.firstOrNull()?.id
        renderSavedAddresses(binding)
        selectedAddress()?.let(::applySelectedAddressCoordinates)

        binding.addAddressButton.setOnClickListener { openAddressBook(selectOnReturn = true) }

        binding.placeOrderButton.setOnClickListener {
            val selected = selectedAddress()
            if (selected == null) {
                snack(getString(R.string.address_required))
                return@setOnClickListener
            }
            val name = selected.recipientName
            val phone = selected.phone
            val address = buildString {
                append(selected.formattedAddress)
                selected.instructions.takeIf(String::isNotBlank)?.let { append("\nDelivery instructions: ").append(it) }
            }
            if (!Validators.isName(name)) {
                snack(getString(R.string.error_name))
                return@setOnClickListener
            }
            if (!Validators.isPhone(phone)) {
                snack(getString(R.string.error_phone))
                return@setOnClickListener
            }
            if (!Validators.isAddress(selected.formattedAddress)) {
                snack(getString(R.string.error_address))
                return@setOnClickListener
            }
            binding.placeOrderButton.isEnabled = false
            viewModel.place(name, phone, address, deliveryLatitude, deliveryLongitude, selected.mapsLink)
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
                    binding.placeOrderButton.isEnabled = viewModel.summary.value.subtotal > 0.0
                    when (event) {
                        is CheckoutEvent.Placed -> {
                            val options = NavOptions.Builder()
                                .setPopUpTo(R.id.homeFragment, false)
                                .build()
                            findNavController().navigate(R.id.confirmationFragment, orderArgs(event.orderId), options)
                        }
                        is CheckoutEvent.AddressesSaved -> {
                            savedAddresses = event.addresses
                            selectedAddressId = event.selectedId
                            renderSavedAddresses(binding)
                            selectedAddress()?.let(::applySelectedAddressCoordinates)
                        }
                        is CheckoutEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }

    private fun selectedAddress(): DeliveryAddress? = savedAddresses.firstOrNull { it.id == selectedAddressId }

    private fun openAddressBook(selectOnReturn: Boolean, editAddressId: String = "") {
        findNavController().navigate(
            R.id.addressBookFragment,
            bundleOf(
                AddressBookFragment.ARG_SELECT_ON_RETURN to selectOnReturn,
                AddressBookFragment.ARG_EDIT_ADDRESS_ID to editAddressId,
            ),
        )
    }

    private fun applySelectedAddressCoordinates(address: DeliveryAddress) {
        deliveryLatitude = address.latitude
        deliveryLongitude = address.longitude
    }

    private fun renderSavedAddresses(binding: FragmentCheckoutBinding) {
        binding.savedAddressList.removeAllViews()
        savedAddresses.forEach { address ->
            val item = LayoutInflater.from(requireContext()).inflate(R.layout.item_saved_address, binding.savedAddressList, false)
            val selected = address.id == selectedAddressId
            val card = item.findViewById<MaterialCardView>(R.id.addressCard)
            card.strokeColor = ContextCompat.getColor(requireContext(), if (selected) R.color.orange else R.color.line)
            card.strokeWidth = resources.getDimensionPixelSize(if (selected) R.dimen.address_card_selected_stroke else R.dimen.address_card_stroke)
            item.findViewById<TextView>(R.id.addressLabel).text = buildString {
                append(address.label)
                if (address.isDefault) append(" · ").append(getString(R.string.default_address))
            }
            item.findViewById<TextView>(R.id.addressText).text = address.formattedAddress
            item.findViewById<TextView>(R.id.addressRecipient).text = listOf(address.recipientName, address.phone)
                .filter(String::isNotBlank)
                .joinToString(" · ")
            item.findViewById<android.widget.RadioButton>(R.id.addressSelected).isChecked = selected
            card.setOnClickListener {
                selectedAddressId = address.id
                renderSavedAddresses(binding)
                applySelectedAddressCoordinates(address)
            }
            item.findViewById<View>(R.id.editAddressButton).setOnClickListener { openAddressBook(true, address.id) }
            binding.savedAddressList.addView(item)
        }
    }

    private fun showAddressEditor(existing: DeliveryAddress?) {
        val content = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_delivery_address, null)
        val name = content.findViewById<EditText>(R.id.recipientNameInput)
        val phone = content.findViewById<EditText>(R.id.recipientPhoneInput)
        val street = content.findViewById<EditText>(R.id.streetAddressInput)
        val area = content.findViewById<EditText>(R.id.areaInput)
        val mapsLink = content.findViewById<EditText>(R.id.mapsLinkInput)
        val mapsLinkLayout = content.findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.mapsLinkLayout)
        val apartment = content.findViewById<EditText>(R.id.apartmentInput)
        val postalCode = content.findViewById<EditText>(R.id.postalCodeInput)
        val city = content.findViewById<EditText>(R.id.cityInput)
        val instructions = content.findViewById<EditText>(R.id.instructionsInput)
        val labels = content.findViewById<MaterialButtonToggleGroup>(R.id.addressLabels)
        val makeDefault = content.findViewById<CheckBox>(R.id.defaultAddressCheck)
        val user = viewModel.user
        val recipientChoice = content.findViewById<android.widget.RadioGroup>(R.id.recipientChoice)
        name.setText(existing?.recipientName ?: user?.name.orEmpty())
        phone.setText(existing?.phone ?: user?.phone.orEmpty())
        val isSelf = existing == null || (user != null && existing.recipientName == user.name && existing.phone == user.phone)
        recipientChoice.check(if (isSelf) R.id.recipientMyself else R.id.recipientSomeoneElse)
        recipientChoice.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.recipientMyself) {
                name.setText(user?.name.orEmpty())
                phone.setText(user?.phone.orEmpty())
            } else if (existing == null || isSelf) {
                name.text = null
                phone.text = null
            }
        }
        street.setText(existing?.streetAddress.orEmpty())
        area.setText(existing?.area.orEmpty())
        mapsLink.setText(existing?.mapsLink.orEmpty())
        apartment.setText(existing?.apartment.orEmpty())
        postalCode.setText(existing?.postalCode.orEmpty())
        city.setText(existing?.city.orEmpty())
        instructions.setText(existing?.instructions.orEmpty())
        labels.check(
            when (existing?.label ?: getString(R.string.address_home)) {
                getString(R.string.address_work) -> R.id.workLabel
                getString(R.string.address_hotel) -> R.id.hotelLabel
                getString(R.string.address_other) -> R.id.otherLabel
                else -> R.id.homeLabel
            },
        )
        makeDefault.isChecked = existing?.isDefault ?: savedAddresses.isEmpty()

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (existing == null) R.string.add_new_address else R.string.edit_delivery_address)
            .setView(content)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save_address, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val label = when (labels.checkedButtonId) {
                    R.id.workLabel -> getString(R.string.address_work)
                    R.id.hotelLabel -> getString(R.string.address_hotel)
                    R.id.otherLabel -> getString(R.string.address_other)
                    else -> getString(R.string.address_home)
                }
                val address = DeliveryAddress(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    label = label,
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
                if (!Validators.isName(address.recipientName)) {
                    name.error = getString(R.string.error_name)
                    return@setOnClickListener
                }
                if (!Validators.isPhone(address.phone)) {
                    phone.error = getString(R.string.error_phone)
                    return@setOnClickListener
                }
                if (!Validators.isAddress(address.formattedAddress)) {
                    street.error = getString(R.string.error_address)
                    return@setOnClickListener
                }
                val mapUrl = address.mapsLink.takeIf(String::isNotBlank)?.let(android.net.Uri::parse)
                val validMapUrl = mapUrl == null || (mapUrl.scheme == "https" &&
                    (mapUrl.host == "maps.app.goo.gl" || mapUrl.host == "maps.google.com" ||
                        mapUrl.host == "www.google.com" || mapUrl.host == "google.com"))
                if (!validMapUrl) {
                    mapsLinkLayout.error = getString(R.string.google_maps_link_error)
                    return@setOnClickListener
                }
                mapsLinkLayout.error = null
                val nextAddresses = (savedAddresses.filterNot { it.id == address.id } + address).map { saved ->
                    saved.copy(isDefault = if (address.isDefault) saved.id == address.id else saved.isDefault)
                }
                viewModel.saveAddresses(nextAddresses, address.id)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private companion object {
        const val LEGACY_ADDRESS_ID = "legacy-home-address"
    }
}

data class CheckoutSummary(val lines: String, val subtotal: Double)

sealed interface CheckoutEvent {
    data class Placed(val orderId: String) : CheckoutEvent
    data class AddressesSaved(
        val addresses: List<DeliveryAddress>,
        val selectedId: String?,
    ) : CheckoutEvent
    data class Message(val text: String) : CheckoutEvent
}

class CheckoutViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as FursatApp).container
    val user = (container.auth.session.value as? Session.Ready)?.user
    fun currentUser() = container.auth.current()
    val summary = container.cart.items.map { items -> items.toSummary() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), container.cart.currentItems().toSummary())
    private val _events = MutableSharedFlow<CheckoutEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()
    private var placing = false

    fun saveAddresses(addresses: List<DeliveryAddress>, selectedId: String?) {
        viewModelScope.launch {
            container.auth.saveDeliveryAddresses(addresses)
                .onSuccess { _events.emit(CheckoutEvent.AddressesSaved(it.savedAddresses, selectedId)) }
                .onFailure { _events.emit(CheckoutEvent.Message(it.message ?: "Could not save this address")) }
        }
    }

    fun place(name: String, phone: String, address: String, latitude: Double?, longitude: Double?, mapsLink: String?) {
        if (placing) return
        placing = true
        viewModelScope.launch {
            val result = container.orders.place(name, phone, address, latitude, longitude, mapsLink)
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
