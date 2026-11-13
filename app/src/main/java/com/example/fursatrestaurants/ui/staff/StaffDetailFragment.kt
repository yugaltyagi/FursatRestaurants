package com.example.fursatrestaurants.ui.staff

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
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
        IncomingOrderAlertService.stop(requireContext())
        val binding = FragmentStaffDetailBinding.bind(view)
        binding.toolbar.back(getString(R.string.kitchen))
        leaveIfMissing(orderViewModel)
        binding.advanceButton.setOnClickListener {
            val order = orderViewModel.order.value ?: return@setOnClickListener
            val next = order.status.next() ?: return@setOnClickListener
            binding.advanceButton.isEnabled = false
            actionViewModel.advance(order.id, next)
        }
        collectStarted {
            launch {
                orderViewModel.order.collect { order ->
                    if (order == null) return@collect
                    binding.toolbar.title = order.id
                    binding.customerName.text = order.customerName
                    binding.customerPhone.text = order.phone
                    binding.customerAddress.text = order.address
                    binding.steps.setStatus(order.status)
                    binding.items.text = order.linesText()
                    binding.total.text = money(order.total)
                    val next = order.status.next()
                    binding.advanceButton.isEnabled = next != null
                    binding.advanceButton.text = if (next == null) {
                        getString(R.string.order_delivered_done)
                    } else {
                        getString(R.string.mark_as, next.label)
                    }
                }
            }
            launch {
                actionViewModel.messages.collect { message ->
                    binding.advanceButton.isEnabled = orderViewModel.order.value?.status?.next() != null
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
            result.onSuccess { _messages.emit("Status updated") }
                .onFailure { _messages.emit(it.message ?: "Could not update the status") }
        }
    }
}
