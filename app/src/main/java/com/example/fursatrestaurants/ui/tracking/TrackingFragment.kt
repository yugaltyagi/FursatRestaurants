package com.example.fursatrestaurants.ui.tracking

import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.OrderStatus
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentTrackingBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.bindStatus
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.fursat
import com.example.fursatrestaurants.ui.common.orderArgs
import com.example.fursatrestaurants.ui.orders.OrderDetailViewModel
import com.example.fursatrestaurants.ui.orders.leaveIfMissing
import com.example.fursatrestaurants.ui.orders.linesText
import com.example.fursatrestaurants.util.money
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.ceil

class TrackingFragment : Fragment(R.layout.fragment_tracking) {
    private val viewModel: OrderDetailViewModel by viewModels {
        OrderDetailViewModel.factory(requireActivity().application, requireArguments().getString(Args.ORDER_ID).orEmpty())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentTrackingBinding.bind(view)
        binding.toolbar.back(getString(R.string.track_order))
        leaveIfMissing(viewModel)
        collectStarted {
            viewModel.order.collect { order ->
                binding.progress.isVisible = order == null
                binding.content.isVisible = order != null
                if (order == null) return@collect
                binding.orderId.text = order.id
                binding.status.bindStatus(order.status)
                binding.steps.setOrder(order)
                bindArrival(binding, order)
                binding.summary.text = order.linesText()
                binding.address.text = order.address
                binding.total.text = money(order.total)
                val userId = (fursat().auth.session.value as? Session.Ready)?.user?.id
                val canRate = order.status == OrderStatus.DELIVERED && order.rating == null && order.userId == userId
                binding.rateButton.isVisible = canRate
                binding.ratedNote.isVisible = order.rating != null
                binding.ratedNote.text = order.feedback?.let { "${order.rating} ★  $it" } ?: "${order.rating} ★"
                binding.rateButton.setOnClickListener {
                    findNavController().navigate(R.id.ratingFragment, orderArgs(order.id))
                }
            }
            launch {
                while (true) {
                    delay(60_000)
                    viewModel.order.value?.let { bindArrival(binding, it) }
                }
            }
        }
    }

    private fun bindArrival(binding: FragmentTrackingBinding, order: com.example.fursatrestaurants.data.model.Order) {
        val arrivalAt = order.estimatedArrivalAt
        binding.arrivalCard.isVisible = arrivalAt != null && order.status != OrderStatus.REJECTED
        if (arrivalAt == null) return
        val formatter = DateFormat.getTimeFormat(requireContext())
        binding.arrivalTime.text = formatter.format(arrivalAt)
        val remainingMinutes = ceil(((arrivalAt - System.currentTimeMillis()).coerceAtLeast(0) / 60_000.0)).toInt()
        val prep = order.estimatedPrepMinutes ?: 0
        val travel = order.estimatedDeliveryMinutes ?: 0
        val distance = order.distanceKm?.let { String.format(java.util.Locale.getDefault(), " · %.1f km", it) }.orEmpty()
        binding.arrivalDetail.text = "~$remainingMinutes min · ${prep} min cooking + ${travel} min delivery$distance"
    }
}
