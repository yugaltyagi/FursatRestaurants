package com.example.fursatrestaurants.ui.auth

import android.app.Application
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.animation.DecelerateInterpolator
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.FragmentLoginBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.openRole
import com.example.fursatrestaurants.ui.common.snack
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class LoginFragment : Fragment(R.layout.fragment_login) {
    private val viewModel: LoginViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentLoginBinding.bind(view)
        binding.loginButton.setOnClickListener {
            viewModel.login(
                binding.identifierInput.text?.toString().orEmpty(),
                binding.passwordInput.text?.toString().orEmpty(),
            )
        }
        binding.passwordInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) binding.loginButton.performClick()
            actionId == EditorInfo.IME_ACTION_DONE
        }
        binding.otpButton.setOnClickListener {
            if (!findNavController().popBackStack(R.id.otpFragment, false)) {
                findNavController().navigate(R.id.otpFragment)
            }
        }
        binding.signupButton.isVisible = true
        binding.signupButton.setOnClickListener {
            findNavController().navigate(R.id.signupFragment)
        }
        animateEntrance(binding)

        binding.demoCard.isVisible = !viewModel.firebaseMode
        binding.demoCustomer.setOnClickListener {
            findNavController().navigateUp()
        }
        binding.demoKitchen.setOnClickListener {
            binding.identifierInput.setText("staff@fursat.com")
            binding.passwordInput.setText("staff123")
        }
        binding.demoAdmin.setOnClickListener {
            binding.identifierInput.setText("admin@fursat.com")
            binding.passwordInput.setText("admin123")
        }

        collectStarted {
            launch {
                viewModel.loading.collect { loading ->
                    binding.loginButton.isEnabled = !loading
                    binding.otpButton.isEnabled = !loading
                }
            }
            launch {
                viewModel.events.collect { event ->
                    when (event) {
                        is AuthEvent.SignedIn -> openRole(event.role)
                        AuthEvent.NeedsProfileSetup -> findNavController().navigate(R.id.customerProfileSetupFragment)
                        is AuthEvent.Message -> snack(event.text)
                    }
                }
            }
        }
    }

    private fun animateEntrance(binding: com.example.fursatrestaurants.databinding.FragmentLoginBinding) {
        val views = listOf<View>(
            binding.brandLogo,
            binding.welcomeTitle,
            binding.loginSubtitle,
            binding.identifierLayout,
            binding.passwordLayout,
            binding.loginButton,
            binding.otpButton,
            binding.signupButton,
            binding.demoCard,
        ).filter { it.visibility == View.VISIBLE }
        binding.root.post {
            views.forEachIndexed { index, item ->
                item.alpha = 0f
                item.translationY = 18f
                item.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(index * 55L)
                    .setDuration(360L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }
}

sealed interface AuthEvent {
    data class SignedIn(val role: UserRole) : AuthEvent
    data object NeedsProfileSetup : AuthEvent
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
            result.onSuccess {
                if (it.role == UserRole.CUSTOMER && !it.profileSetupComplete) {
                    _events.emit(AuthEvent.NeedsProfileSetup)
                } else {
                    _events.emit(AuthEvent.SignedIn(it.role))
                }
            }
                .onFailure { _events.emit(AuthEvent.Message(it.message ?: "Sign in failed")) }
        }
    }
}
