package com.example.fursatrestaurants.ui.staff

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.notifications.IncomingOrderAlertService
import com.example.fursatrestaurants.databinding.FragmentStaffDetailBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.ui.orders.OrderDetailViewModel
import com.example.fursatrestaurants.ui.orders.leaveIfMissing
import com.example.fursatrestaurants.ui.orders.linesText
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class StaffDetailFragment : Fragment(R.layout.fragment_staff_detail) {
    private val orderViewModel: OrderDetailViewModel by viewModels {
        OrderDetailViewModel.factory(requireActivity().application, requireArguments().getString(Args.ORDER_ID).orEmpty())
    }
    private val actionViewModel: StaffActionViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentStaffDetailBinding.bind(view)
        binding.toolbar.back(getString(R.string.kitchen))
        leaveIfMissing(orderViewModel)
        binding.advanceButton.setOnClickListener {
            val order = orderViewModel.order.value ?: return@setOnClickListener
            if (order.status == OrderStatus.RECEIVED) {
                binding.advanceButton.isEnabled = false
                actionViewModel.respond(order.id, accepted = true)
                return@setOnClickListener
            }
            val next = order.status.next() ?: return@setOnClickListener
            binding.advanceButton.isEnabled = false
            actionViewModel.advance(order.id, next)
        }
        binding.rejectButton.setOnClickListener {
            val order = orderViewModel.order.value ?: return@setOnClickListener
            confirm(
                getString(R.string.reject_order_title),
                getString(R.string.reject_order_confirmation),
                getString(R.string.reject_order),
            ) {
                binding.rejectButton.isEnabled = false
                actionViewModel.respond(order.id, accepted = false)
            }
        }
        binding.navigateButton.setOnClickListener {
            val order = orderViewModel.order.value ?: return@setOnClickListener
            val hasCoordinates = order.deliveryLatitude != null && order.deliveryLongitude != null
            val destination = if (hasCoordinates) {
                "${order.deliveryLatitude},${order.deliveryLongitude}"
            } else {
                order.address
            }
            if (destination.isBlank()) {
                snack(getString(R.string.delivery_location_missing))
                return@setOnClickListener
            }
            val navigationUri = Uri.parse(
                "google.navigation:q=${Uri.encode(destination, ",")}&mode=d",
            )
            val mapsIntent = Intent(Intent.ACTION_VIEW, navigationUri)
                .setPackage("com.google.android.apps.maps")
            val openedInMaps = runCatching { startActivity(mapsIntent) }.isSuccess
            if (openedInMaps) return@setOnClickListener

            val directions = Uri.parse("https://www.google.com/maps/dir/").buildUpon()
                .appendQueryParameter("api", "1")
                .appendQueryParameter("destination", destination)
                .appendQueryParameter("travelmode", "driving")
                .appendQueryParameter("dir_action", "navigate")
                .build()
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, directions)) }
                .onFailure { snack(getString(R.string.maps_app_unavailable)) }
        }
        collectStarted {
            launch {
                orderViewModel.order.collect { order ->
                    if (order == null) return@collect
                    binding.toolbar.title = order.id
                    binding.customerName.text = order.customerName
                    binding.customerPhone.text = order.phone
                    binding.customerAddress.text = order.address
                    val shouldOfferDeliveryRoute = order.status == OrderStatus.READY || order.status == OrderStatus.OUT_FOR_DELIVERY
                    val hasMapDestination = order.address.isNotBlank() || !order.deliveryMapsLink.isNullOrBlank() ||
                        (order.deliveryLatitude != null && order.deliveryLongitude != null)
                    binding.navigateButton.isVisible = shouldOfferDeliveryRoute && hasMapDestination
                    binding.locationMissing.isVisible = shouldOfferDeliveryRoute && !hasMapDestination
                    binding.navigateButton.setText(R.string.get_me_to_location)
                    binding.steps.setStatus(order.status)
                    binding.items.text = order.linesText()
                    binding.total.text = money(order.total)
                    binding.rejectButton.isVisible = order.status == OrderStatus.RECEIVED
                    binding.rejectButton.isEnabled = order.status == OrderStatus.RECEIVED
                    val next = order.status.next()
                    binding.advanceButton.isEnabled = next != null
                    binding.advanceButton.text = if (order.status == OrderStatus.RECEIVED) {
                        getString(R.string.accept_order)
                    } else if (next == null) {
                        getString(R.string.order_delivered_done)
                    } else {
                        getString(R.string.mark_as, next.label)
                    }
                }
            }
            launch {
                actionViewModel.messages.collect { message ->
                    binding.advanceButton.isEnabled = orderViewModel.order.value?.status?.next() != null
                    binding.rejectButton.isEnabled = orderViewModel.order.value?.status == OrderStatus.RECEIVED
                    snack(message)
                }
            }
        }
    }
}

class StaffActionViewModel(app: Application) : AndroidViewModel(app) {
    private val orders = (app as FursatApp).container.orders
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun advance(orderId: String, status: com.example.fursatrestaurants.data.model.OrderStatus) {
        viewModelScope.launch {
            val result = orders.updateStatus(orderId, status)
            result.onFailure { _messages.emit(it.message ?: "Could not update the status") }
        }
    }

    fun respond(orderId: String, accepted: Boolean) {
        viewModelScope.launch {
            val result = orders.respondToIncomingOrder(orderId, accepted)
            result.onSuccess {
                IncomingOrderAlertService.clearOrder(getApplication(), orderId)
            }.onFailure { _messages.emit(it.message ?: "Could not respond to the order") }
        }
    }
}
