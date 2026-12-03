package com.example.fursatrestaurants.ui.auth

import android.app.Application
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.databinding.FragmentSignupBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.snack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SignupFragment : Fragment(R.layout.fragment_signup) {
    private val viewModel: SignupViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentSignupBinding.bind(view)
        binding.toolbar.back("")
        binding.signupButton.setOnClickListener {
            viewModel.signup(
                binding.emailInput.text?.toString().orEmpty(),
                binding.passwordInput.text?.toString().orEmpty(),
            )
        }
        binding.loginLink.setOnClickListener { findNavController().navigateUp() }
        collectStarted {
            launch {
                viewModel.loading.collect { binding.signupButton.isEnabled = !it }
            }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        is SignupEvent.Created -> {
                            Toast.makeText(requireContext(), "Verification email sent. Verify it, then sign in to finish your profile.", Toast.LENGTH_LONG).show()
                            findNavController().navigate(R.id.loginFragment)
                        }
                        is SignupEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }
}

sealed interface SignupEvent {
    data object Created : SignupEvent
    data class Message(val text: String) : SignupEvent
}

class SignupViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _events = MutableSharedFlow<SignupEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun signup(email: String, password: String) {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            val result = auth.registerCustomerWithEmail(email, password)
            _loading.value = false
            result.onSuccess { _events.emit(SignupEvent.Created) }
                .onFailure { _events.emit(SignupEvent.Message(it.message ?: "Could not create your account")) }
        }
    }
}
