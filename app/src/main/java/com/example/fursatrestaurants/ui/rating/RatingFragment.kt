package com.example.fursatrestaurants.ui.rating

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.databinding.FragmentRatingBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.snack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class RatingFragment : Fragment(R.layout.fragment_rating) {
    private val viewModel: RatingViewModel by viewModels {
        RatingViewModel.factory(requireActivity().application, requireArguments().getString(Args.ORDER_ID).orEmpty())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentRatingBinding.bind(view)
        binding.toolbar.back(getString(R.string.rating_title))
        binding.submitButton.setOnClickListener {
            val stars = binding.ratingBar.rating.toInt()
            if (stars !in 1..5) {
                snack(getString(R.string.error_rating))
                return@setOnClickListener
            }
            binding.submitButton.isEnabled = false
            viewModel.submit(stars, binding.reviewInput.text?.toString().orEmpty())
        }
        collectStarted {
            viewModel.events.collect { event ->
                binding.submitButton.isEnabled = true
                when (event) {
                    RatingEvent.Saved -> {
                        snack(getString(R.string.feedback_thanks))
                        findNavController().navigateUp()
                    }
                    is RatingEvent.Message -> snack(event.text)
                }
            }
        }
    }
}

sealed interface RatingEvent {
    data object Saved : RatingEvent
    data class Message(val text: String) : RatingEvent
}

class RatingViewModel(app: Application, private val orderId: String) : AndroidViewModel(app) {
    private val orders = (app as FursatApp).container.orders
    private val _events = MutableSharedFlow<RatingEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun submit(stars: Int, note: String) {
        viewModelScope.launch {
            val result = orders.submitFeedback(orderId, stars, note)
            result.onSuccess { _events.emit(RatingEvent.Saved) }
                .onFailure { _events.emit(RatingEvent.Message(it.message ?: "Could not send your feedback")) }
        }
    }

    companion object {
        fun factory(app: Application, orderId: String) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return RatingViewModel(app, orderId) as T
            }
        }
    }
}
