package com.example.fursatrestaurants.ui.staff

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.notifications.IncomingOrderAlertService
import com.example.fursatrestaurants.databinding.FragmentStaffDetailBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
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
        var promptRejection = savedInstanceState == null && requireArguments().getBoolean(ARG_PROMPT_REJECTION)
        if (promptRejection) requireArguments().putBoolean(ARG_PROMPT_REJECTION, false)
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
            showRejectionDialog(binding)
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
                    binding.paymentInfo.text = order.paymentSummary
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
                    if (promptRejection && order.status == OrderStatus.RECEIVED) {
                        promptRejection = false
                        binding.rejectButton.post { showRejectionDialog(binding) }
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

    private fun showRejectionDialog(binding: FragmentStaffDetailBinding) {
        val order = orderViewModel.order.value ?: return
        val reasons = resources.getStringArray(R.array.order_rejection_reasons)
        val content = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val choices = RadioGroup(requireContext()).apply { orientation = RadioGroup.VERTICAL }
        val radioIds = reasons.map { reason ->
            val id = View.generateViewId()
            choices.addView(RadioButton(requireContext()).apply {
                this.id = id
                text = reason
                setPadding(0, dp(7), 0, dp(7))
            })
            id
        }
        val otherInput = TextInputLayout(requireContext()).apply {
            hint = getString(R.string.rejection_reason_other_hint)
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) }
            addView(TextInputEditText(context).apply {
                minLines = 2
                maxLines = 4
                filters = arrayOf(android.text.InputFilter.LengthFilter(200))
                inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                    android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            })
        }
        val validation = TextView(requireContext()).apply {
            setTextColor(context.getColor(R.color.danger))
            textSize = 13f
            visibility = View.GONE
            setPadding(0, dp(6), 0, 0)
        }
        choices.setOnCheckedChangeListener { _, checkedId ->
            otherInput.visibility = if (checkedId == radioIds.lastOrNull()) View.VISIBLE else View.GONE
            otherInput.error = null
            validation.visibility = View.GONE
        }
        content.addView(choices)
        content.addView(otherInput)
        content.addView(validation)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.reject_order_title)
            .setView(content)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.reject_order, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val selectedIndex = radioIds.indexOf(choices.checkedRadioButtonId)
                if (selectedIndex < 0) {
                    validation.setText(R.string.choose_rejection_reason_error)
                    validation.visibility = View.VISIBLE
                    return@setOnClickListener
                }
                val reason = if (selectedIndex == reasons.lastIndex) {
                    otherInput.editText?.text?.toString()?.trim().orEmpty()
                } else reasons[selectedIndex]
                if (reason.isBlank()) {
                    otherInput.error = getString(R.string.rejection_reason_required)
                    return@setOnClickListener
                }
                binding.rejectButton.isEnabled = false
                actionViewModel.respond(order.id, accepted = false, rejectionReason = reason)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val ARG_PROMPT_REJECTION = "promptReject"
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

    fun respond(orderId: String, accepted: Boolean, rejectionReason: String? = null) {
        viewModelScope.launch {
            val result = orders.respondToIncomingOrder(orderId, accepted, rejectionReason)
            result.onSuccess {
                IncomingOrderAlertService.clearOrder(getApplication(), orderId)
            }.onFailure { _messages.emit(it.message ?: "Could not respond to the order") }
        }
    }
}
