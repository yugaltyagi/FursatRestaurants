package com.example.fursatrestaurants.ui.address

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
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
import com.example.fursatrestaurants.databinding.FragmentAddressBookBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.snack
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class AddressBookFragment : Fragment(R.layout.fragment_address_book) {
    private val viewModel: AddressBookViewModel by viewModels()
    private var addresses = emptyList<DeliveryAddress>()
    private var selectedAddressId: String? = null
    private val selectOnReturn by lazy { requireArguments().getBoolean(ARG_SELECT_ON_RETURN) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAddressBookBinding.bind(view)
        binding.toolbar.back(getString(R.string.my_addresses))
        binding.useAddressButton.isVisible = selectOnReturn
        selectedAddressId = requireArguments().getString(ARG_EDIT_ADDRESS_ID).orEmpty().ifBlank { null }

        binding.addAddressButton.setOnClickListener { openMapForNewAddress() }
        binding.useAddressButton.setOnClickListener {
            val selected = selectedAddressId
            if (selected == null) {
                snack(getString(R.string.select_address_first))
                return@setOnClickListener
            }
            findNavController().previousBackStackEntry?.savedStateHandle?.set(RESULT_ADDRESS_ID, selected)
            findNavController().navigateUp()
        }
        findNavController().currentBackStackEntry?.savedStateHandle
            ?.getLiveData<String>(RESULT_SAVED_ADDRESS_ID)
            ?.observe(viewLifecycleOwner) { savedId ->
                if (!savedId.isNullOrBlank()) {
                    selectedAddressId = savedId
                    renderAddresses(binding)
                    findNavController().currentBackStackEntry?.savedStateHandle?.remove<String>(RESULT_SAVED_ADDRESS_ID)
                }
            }

        collectStarted {
            launch {
                viewModel.user.collect { user ->
                    if (user == null) return@collect
                    addresses = user.savedAddresses.ifEmpty {
                        user.address.takeIf(String::isNotBlank)?.let { legacy ->
                            listOf(DeliveryAddress(LEGACY_ADDRESS_ID, getString(R.string.address_home), user.name, user.phone, legacy, isDefault = true))
                        }.orEmpty()
                    }
                    if (selectedAddressId == null || addresses.none { it.id == selectedAddressId }) {
                        selectedAddressId = addresses.firstOrNull { it.isDefault }?.id ?: addresses.firstOrNull()?.id
                    }
                    renderAddresses(binding)
                }
            }
        }
    }

    private fun openEditor(address: DeliveryAddress? = null) {
        findNavController().navigate(
            R.id.addressEditorFragment,
            bundleOf(AddressEditorFragment.ARG_ADDRESS_ID to address?.id.orEmpty()),
        )
    }

    private fun openMapForNewAddress() {
        findNavController().navigate(
            R.id.mapPickerFragment,
            bundleOf(
                MapPickerFragment.ARG_OPEN_EDITOR to true,
                MapPickerFragment.ARG_LATITUDE to "",
                MapPickerFragment.ARG_LONGITUDE to "",
            ),
        )
    }

    private fun renderAddresses(binding: FragmentAddressBookBinding) {
        binding.addressList.removeAllViews()
        binding.emptyState.isVisible = addresses.isEmpty()
        addresses.forEach { address ->
            val item = LayoutInflater.from(requireContext()).inflate(R.layout.item_saved_address, binding.addressList, false)
            val card = item.findViewById<MaterialCardView>(R.id.addressCard)
            val selected = address.id == selectedAddressId
            card.strokeColor = ContextCompat.getColor(requireContext(), if (selected && selectOnReturn) R.color.sage else R.color.line)
            card.setCardBackgroundColor(
                ContextCompat.getColor(requireContext(), if (selected && selectOnReturn) R.color.sage_soft else R.color.white),
            )
            card.strokeWidth = resources.getDimensionPixelSize(if (selected && selectOnReturn) R.dimen.address_card_selected_stroke else R.dimen.address_card_stroke)
            item.findViewById<TextView>(R.id.addressLabel).text = buildString {
                append(address.label)
                if (address.isDefault) append(" · ").append(getString(R.string.default_address))
            }
            item.findViewById<TextView>(R.id.addressText).text = address.formattedAddress
            item.findViewById<TextView>(R.id.addressRecipient).text = listOf(address.recipientName, address.phone)
                .filter(String::isNotBlank).joinToString(" · ")
            item.findViewById<RadioButton>(R.id.addressSelected).apply {
                isVisible = selectOnReturn
                isChecked = selected
            }
            card.setOnClickListener {
                if (selectOnReturn) {
                    selectedAddressId = address.id
                    renderAddresses(binding)
                }
            }
            item.findViewById<View>(R.id.editAddressButton).setOnClickListener { openEditor(address) }
            val deleteButton = item.findViewById<View>(R.id.deleteAddressButton)
            deleteButton.setOnClickListener {
                confirm(
                    getString(R.string.delete_address_title),
                    getString(R.string.delete_address_message, address.label),
                    getString(R.string.delete_address),
                ) {
                    deleteButton.isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        val latestAddresses = viewModel.currentUser()?.savedAddresses.orEmpty()
                        viewModel.saveAddresses(latestAddresses.filterNot { it.id == address.id })
                            .onFailure { error ->
                                deleteButton.isEnabled = true
                                snack(error.message ?: "Could not delete this address")
                            }
                    }
                }
            }
            binding.addressList.addView(item)
        }
        binding.useAddressButton.isEnabled = selectedAddressId != null
    }

    companion object {
        const val ARG_SELECT_ON_RETURN = "selectOnReturn"
        const val ARG_EDIT_ADDRESS_ID = "editAddressId"
        const val RESULT_ADDRESS_ID = "delivery_address_id"
        const val RESULT_SAVED_ADDRESS_ID = "saved_address_id"
        private const val LEGACY_ADDRESS_ID = "legacy-home-address"
    }
}

class AddressBookViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    val user = auth.session.map { (it as? Session.Ready)?.user }
    fun currentUser() = auth.current()
    suspend fun saveAddresses(addresses: List<DeliveryAddress>) = auth.saveDeliveryAddresses(addresses)
}
