package com.example.fursatrestaurants.ui.checkout

import android.app.Application
import android.content.DialogInterface
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import com.google.firebase.functions.FirebaseFunctions
import com.cashfree.pg.api.CFPaymentGatewayService
import com.cashfree.pg.core.api.CFSession
import com.cashfree.pg.core.api.webcheckout.CFWebCheckoutPayment
import com.cashfree.pg.ui.api.upi.intent.CFUPIIntentCheckout
import com.cashfree.pg.ui.api.upi.intent.CFUPIIntentCheckoutPayment
import com.cashfree.pg.core.api.callback.CFCheckoutResponseCallback
import com.cashfree.pg.core.api.utils.CFErrorResponse
import com.cashfree.pg.core.api.exception.CFException
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.core.os.bundleOf
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.repo.CartRepository
import com.example.fursatrestaurants.ui.cart.CartAdapter
import com.example.fursatrestaurants.ui.common.confirm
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
    private var canDeliverToSelectedAddress = false
    private var placingOrder = false
    private var selectedPayment = "cod"
    private var pendingOnlineOrderId: String? = null
    private var verificationInProgress = false
    private val paymentVerificationHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingOnlineOrderId = savedInstanceState?.getString(STATE_PENDING_ONLINE_ORDER_ID)
        CFPaymentGatewayService.initialize(requireContext().applicationContext)
        CFPaymentGatewayService.getInstance().setCheckoutCallback(object : CFCheckoutResponseCallback {
            override fun onPaymentVerify(orderID: String) {
                verifyPayment(pendingOnlineOrderId ?: orderID)
            }

            override fun onPaymentFailure(cfErrorResponse: CFErrorResponse, orderID: String) {
                snack("Payment was not completed. You can try again.")
                verifyPayment(pendingOnlineOrderId ?: orderID)
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pendingOnlineOrderId?.let { outState.putString(STATE_PENDING_ONLINE_ORDER_ID, it) }
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        pendingOnlineOrderId?.let { verifyPayment(it) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentCheckoutBinding.bind(view)
        binding.toolbar.back("Your order")
        val cartAdapter = CartAdapter(
            onIncrease = { item ->
                if (item.quantity < CartRepository.MAX_QUANTITY) viewModel.setCartQuantity(item.key, item.quantity + 1)
            },
            onDecrease = { item -> if (item.quantity > 1) viewModel.setCartQuantity(item.key, item.quantity - 1) },
            onRemove = { item ->
                confirm(getString(R.string.remove_item_title), getString(R.string.remove_item_message, item.name), getString(R.string.remove)) {
                    viewModel.removeCartItem(item.key)
                }
            },
        )
        binding.checkoutCartList.layoutManager = LinearLayoutManager(requireContext())
        binding.checkoutCartList.adapter = cartAdapter
        findNavController().currentBackStackEntry?.savedStateHandle
            ?.getLiveData<String>(AddressBookFragment.RESULT_ADDRESS_ID)
            ?.observe(viewLifecycleOwner) { addressId ->
                if (addressId.isNullOrBlank()) return@observe
                savedAddresses = viewModel.currentUser()?.savedAddresses.orEmpty()
                selectedAddressId = addressId
                selectedAddress()?.let(::applySelectedAddressCoordinates)
                updateBranchAvailability(binding)
                updateDeliveryEstimate(binding)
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
        selectedAddress()?.let(::applySelectedAddressCoordinates)
        updateBranchAvailability(binding)
        updateDeliveryEstimate(binding)

        binding.addAddressButton.setOnClickListener { openAddressBook(selectOnReturn = true) }
        binding.paymentOptions.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                selectedPayment = when (checkedId) {
                    R.id.paymentUpi -> "upi"
                    R.id.paymentCard -> "card"
                    else -> "cod"
                }
                val subtotal = viewModel.summary.value.subtotal
                val action = if (selectedPayment == "cod") "Place order" else "Continue to payment"
                binding.placeOrderButton.text = "$action · ${money(Pricing.total(subtotal))}"
            }
        }
        binding.placeOrderButton.setOnClickListener {
            if (viewModel.summary.value.subtotal <= 0.0) {
                snack("Your cart is empty. Add an item before placing your order.")
                return@setOnClickListener
            }
            pendingOnlineOrderId?.takeIf { selectedPayment != "cod" }?.let { orderId ->
                startOnlinePayment(orderId)
                return@setOnClickListener
            }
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
            if (deliveryLatitude == null || deliveryLongitude == null) {
                snack("Edit this address and select a precise pin on the map to check delivery availability")
                return@setOnClickListener
            }
            if (!canDeliverToSelectedAddress) {
                snack(viewModel.branchAvailability(deliveryLatitude!!, deliveryLongitude!!).second)
                return@setOnClickListener
            }
            placingOrder = true
            updatePlaceOrderButton(binding)
            viewModel.place(name, phone, address, deliveryLatitude, deliveryLongitude, selected.mapsLink, selectedPayment != "cod")
        }

        collectStarted {
            launch {
                viewModel.branches.collect { updateBranchAvailability(binding) }
            }
            launch {
                viewModel.cartItems.collect { items ->
                    cartAdapter.submitList(items)
                    binding.checkoutCartList.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
                    binding.cartEmptyText.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
                }
            }
            launch {
                viewModel.summary.collect { summary ->
                    binding.totals.bindTotals(summary.subtotal)
                    updateOfferCard(binding, summary.subtotal)
                    val action = if (selectedPayment == "cod") "Place order" else "Continue to payment"
                    binding.placeOrderButton.text = "$action · ${money(Pricing.total(summary.subtotal))}"
                    updatePlaceOrderButton(binding)
                    updateDeliveryEstimate(binding)
                }
            }
            launch {
                viewModel.events.collect { event ->
                    placingOrder = false
                    updatePlaceOrderButton(binding)
                    when (event) {
                        is CheckoutEvent.Placed -> {
                            if (selectedPayment != "cod") {
                                pendingOnlineOrderId = event.orderId
                                startOnlinePayment(event.orderId)
                                return@collect
                            }
                            val options = NavOptions.Builder()
                                .setPopUpTo(R.id.homeFragment, false)
                                .build()
                            findNavController().navigate(R.id.confirmationFragment, orderArgs(event.orderId), options)
                        }
                        is CheckoutEvent.AddressesSaved -> {
                            savedAddresses = event.addresses
                            selectedAddressId = event.selectedId
                            selectedAddress()?.let(::applySelectedAddressCoordinates)
                            updateBranchAvailability(binding)
                            updateDeliveryEstimate(binding)
                        }
                        is CheckoutEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }

    private fun selectedAddress(): DeliveryAddress? = savedAddresses.firstOrNull { it.id == selectedAddressId }

    private fun updateDeliveryEstimate(binding: FragmentCheckoutBinding) {
        val address = selectedAddress()
        val eta = if (address?.latitude != null && address.longitude != null) {
            viewModel.estimateMinutes(address.latitude, address.longitude)
        } else null
        binding.deliveryEstimate.text = eta?.let { "$it min" } ?: "Select a pinned address"
        binding.selectedAddressTag.visibility = if (address == null) View.GONE else View.VISIBLE
        binding.selectedAddressTag.text = address?.label.orEmpty()
        binding.selectedAddressSummary.text = address?.formattedAddress ?: "Choose an address for delivery"
    }

    private fun updateOfferCard(binding: FragmentCheckoutBinding, subtotal: Double) {
        val pricing = Pricing.breakdown(subtotal)
        val nextFreeDelivery = (Pricing.FREE_DELIVERY_THRESHOLD + 0.01 - subtotal).coerceAtLeast(0.0)
        val next10Percent = (Pricing.DISCOUNT_10_THRESHOLD + 0.01 - subtotal).coerceAtLeast(0.0)
        val next20Percent = (Pricing.DISCOUNT_20_THRESHOLD + 0.01 - subtotal).coerceAtLeast(0.0)
        when {
            subtotal > Pricing.DISCOUNT_20_THRESHOLD -> {
                binding.offerStatus.text = "20% OFF UNLOCKED"
                binding.offerMessage.text = "${pricing.discountLabel} applied · ${money(pricing.discountAmount)} saved, plus ${money(Pricing.DELIVERY_FEE)} off delivery."
                binding.offerProgress.progress = 100
            }
            subtotal > Pricing.DISCOUNT_10_THRESHOLD -> {
                binding.offerStatus.text = "10% OFF UNLOCKED"
                binding.offerMessage.text = "${pricing.discountLabel} applied · ${money(pricing.discountAmount)} saved, plus ${money(Pricing.DELIVERY_FEE)} off delivery. Add ${money(next20Percent)} for 20% off."
                binding.offerProgress.progress = (((subtotal - (Pricing.DISCOUNT_10_THRESHOLD + 0.01)) /
                    (Pricing.DISCOUNT_20_THRESHOLD - Pricing.DISCOUNT_10_THRESHOLD)) * 100).toInt().coerceIn(0, 99)
            }
            subtotal > Pricing.FREE_DELIVERY_THRESHOLD -> {
                binding.offerStatus.text = "FREE DELIVERY"
                binding.offerMessage.text = "Free delivery unlocked · ${money(Pricing.DELIVERY_FEE)} saved. Add ${money(next10Percent)} for 10% off."
                binding.offerProgress.progress = (((subtotal - (Pricing.FREE_DELIVERY_THRESHOLD + 1.0)) /
                    (Pricing.DISCOUNT_10_THRESHOLD - Pricing.FREE_DELIVERY_THRESHOLD)) * 100).toInt().coerceIn(0, 99)
            }
            else -> {
                binding.offerStatus.text = "UNLOCK SAVINGS"
                binding.offerMessage.text = "Add ${money(nextFreeDelivery)} for free delivery, or ${money(next10Percent)} for 10% off."
                binding.offerProgress.progress = ((subtotal / (Pricing.FREE_DELIVERY_THRESHOLD + 0.01)) * 100).toInt().coerceIn(0, 99)
            }
        }
    }

    private fun startOnlinePayment(orderId: String) {
        pendingOnlineOrderId = orderId
        FirebaseFunctions.getInstance("asia-south2").getHttpsCallable("createCashfreePaymentSession")
            .call(mapOf("orderId" to orderId)).addOnSuccessListener { result ->
                val data = result.data as? Map<*, *> ?: return@addOnSuccessListener snack("Could not start payment")
                if (data["alreadyPaid"] == true) {
                    finishPaidOrder(orderId)
                    return@addOnSuccessListener
                }
                val cashfreeOrderId = data["orderId"] as? String ?: return@addOnSuccessListener snack("Could not start payment")
                val sessionId = data["paymentSessionId"] as? String ?: return@addOnSuccessListener snack("Could not start payment")
                val environment = if (data["environment"] == "PRODUCTION") CFSession.Environment.PRODUCTION else CFSession.Environment.SANDBOX
                try {
                    val session = CFSession.CFSessionBuilder().setEnvironment(environment)
                        .setOrderId(cashfreeOrderId).setPaymentSessionID(sessionId).build()
                    val gateway = CFPaymentGatewayService.getInstance()
                    if (selectedPayment == "upi") {
                        val upi = CFUPIIntentCheckout.CFUPIIntentBuilder().build()
                        val checkout = CFUPIIntentCheckoutPayment.CFUPIIntentPaymentBuilder()
                            .setSession(session).setCfUPIIntentCheckout(upi).build()
                        gateway.doPayment(requireActivity(), checkout)
                    } else {
                        val checkout = CFWebCheckoutPayment.CFWebCheckoutPaymentBuilder().setSession(session).build()
                        gateway.doPayment(requireActivity(), checkout)
                    }
                } catch (_: CFException) { snack("Could not open payment. Please try again.") }
            }.addOnFailureListener { snack(it.message ?: "Could not start payment") }
    }

    private fun verifyPayment(orderId: String, attempt: Int = 0) {
        if (verificationInProgress) return
        verificationInProgress = true
        FirebaseFunctions.getInstance("asia-south2").getHttpsCallable("verifyCashfreePayment")
            .call(mapOf("orderId" to orderId)).addOnSuccessListener { result ->
                verificationInProgress = false
                val paid = (result.data as? Map<*, *>)?.get("paid") as? Boolean ?: false
                if (paid) {
                    finishPaidOrder(orderId)
                } else retryPaymentVerification(orderId, attempt)
            }.addOnFailureListener {
                verificationInProgress = false
                retryPaymentVerification(orderId, attempt)
            }
    }

    private fun finishPaidOrder(orderId: String) {
        pendingOnlineOrderId = null
        viewModel.clearCart()
        if (!isAdded) return
        val options = NavOptions.Builder().setPopUpTo(R.id.homeFragment, false).build()
        findNavController().navigate(R.id.confirmationFragment, orderArgs(orderId), options)
    }

    private fun retryPaymentVerification(orderId: String, attempt: Int) {
        if (attempt >= MAX_PAYMENT_VERIFICATION_ATTEMPTS) {
            snack("Payment is still being confirmed. Check Your orders shortly.")
            return
        }
        paymentVerificationHandler.postDelayed(
            { verifyPayment(orderId, attempt + 1) },
            PAYMENT_VERIFICATION_RETRY_MS,
        )
    }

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

    private fun updateBranchAvailability(binding: FragmentCheckoutBinding) {
        val lat = deliveryLatitude
        val lon = deliveryLongitude
        val result = if (lat == null || lon == null) {
            false to "Select an address with a map pin to check branch delivery."
        } else viewModel.branchAvailability(lat, lon)
        canDeliverToSelectedAddress = result.first
        binding.branchAvailability.text = result.second
        updatePlaceOrderButton(binding)
    }

    private fun updatePlaceOrderButton(binding: FragmentCheckoutBinding) {
        // Keep validation reachable so the customer gets a clear message about
        // the missing address or delivery pin instead of a silently disabled button.
        binding.placeOrderButton.isEnabled = !placingOrder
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
                getString(R.string.address_pg) -> R.id.pgLabel
                getString(R.string.address_chill_spot) -> R.id.chillSpotLabel
                getString(R.string.address_gym) -> R.id.gymLabel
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
                    R.id.pgLabel -> getString(R.string.address_pg)
                    R.id.chillSpotLabel -> getString(R.string.address_chill_spot)
                    R.id.gymLabel -> getString(R.string.address_gym)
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
        const val STATE_PENDING_ONLINE_ORDER_ID = "pending_online_order_id"
        const val MAX_PAYMENT_VERIFICATION_ATTEMPTS = 8
        const val PAYMENT_VERIFICATION_RETRY_MS = 2_000L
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
    val cartItems = container.cart.items
    val user = (container.auth.session.value as? Session.Ready)?.user
    val branches = container.branches.branches
    fun currentUser() = container.auth.current()
    fun clearCart() = container.cart.clear()
    fun setCartQuantity(key: String, quantity: Int) = container.cart.setQuantity(key, quantity)
    fun removeCartItem(key: String) = container.cart.remove(key)
    fun estimateMinutes(latitude: Double, longitude: Double): Int {
        val distance = container.branches.deliveryDistance(container.branches.nearest(latitude, longitude) ?: return 30, latitude, longitude) ?: return 30
        return com.example.fursatrestaurants.util.KitchenDelivery.AVERAGE_PREPARATION_MINUTES +
            com.example.fursatrestaurants.util.KitchenDelivery.estimatedTravelMinutes(distance)
    }
    fun branchAvailability(latitude: Double, longitude: Double): Pair<Boolean, String> {
        val branch = container.branches.nearest(latitude, longitude)
            ?: return false to "Delivery isn’t available at this address yet."
        val distance = container.branches.deliveryDistance(branch, latitude, longitude)
            ?: return false to "Delivery isn’t available at this address yet."
        return if (distance > branch.deliveryRadiusKm) {
            false to "Delivery isn’t available here. The nearest branch, ${branch.name}, is outside its ${branch.deliveryRadiusKm} km area."
        } else {
            true to "Served by ${branch.name} · ${"%.1f".format(java.util.Locale.getDefault(), distance)} km away"
        }
    }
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

    fun place(name: String, phone: String, address: String, latitude: Double?, longitude: Double?, mapsLink: String?, payOnline: Boolean) {
        if (placing) return
        placing = true
        viewModelScope.launch {
            val result = container.orders.place(name, phone, address, latitude, longitude, mapsLink, payOnline)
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
