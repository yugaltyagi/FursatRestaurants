package com.example.fursatrestaurants.ui.auth

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.UserRole
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Current MVP entry is phone OTP. This fragment immediately opens the OTP screen so
 * email/password fields are never shown. [LoginViewModel.login] is kept for a future
 * release that re-enables Email/Password authentication.
 */
class LoginFragment : Fragment(R.layout.fragment_login) {
    @Suppress("unused")
    private val viewModel: LoginViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (findNavController().currentDestination?.id != R.id.loginFragment) return
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.loginFragment, true)
            .setLaunchSingleTop(true)
            .build()
        findNavController().navigate(R.id.otpFragment, null, options)
    }
}

sealed interface AuthEvent {
    data class SignedIn(val role: UserRole) : AuthEvent
    data class Message(val text: String) : AuthEvent
}

class LoginViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    val firebaseMode = auth.firebaseMode
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _events = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun login(identifier: String, password: String) {
        if (_loading.value) return
        viewModelScope.launch {
            _loading.value = true
            val result = auth.login(identifier, password)
            _loading.value = false
            result.onSuccess { _events.emit(AuthEvent.SignedIn(it.role)) }
                .onFailure { _events.emit(AuthEvent.Message(it.message ?: "Sign in failed")) }
        }
    }
}
