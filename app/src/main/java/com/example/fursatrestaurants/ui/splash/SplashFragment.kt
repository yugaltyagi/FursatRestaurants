package com.example.fursatrestaurants.ui.splash

import android.app.Application
import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentSplashBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.goRoot
import com.example.fursatrestaurants.ui.common.openRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SplashFragment : Fragment(R.layout.fragment_splash) {
    private val viewModel: SplashViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentSplashBinding.bind(view)
        binding.logo.alpha = 0f
        binding.logo.scaleX = 0.86f
        binding.logo.scaleY = 0.86f
        binding.logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(700).start()
        binding.title.alpha = 0f
        binding.tagline.alpha = 0f
        binding.title.animate().alpha(1f).setStartDelay(200).setDuration(450).start()
        binding.tagline.animate().alpha(1f).setStartDelay(320).setDuration(450).start()

        collectStarted {
            viewModel.session.collect { session ->
                when (val ready = viewModel.consume(session)) {
                    is Session.Ready -> if (ready.user.role == com.example.fursatrestaurants.data.model.UserRole.CUSTOMER && !ready.user.profileSetupComplete) {
                        goRoot(R.id.customerProfileSetupFragment)
                    } else {
                        openRole(ready.user.role)
                    }
                    Session.SignedOut -> goRoot(R.id.loginFragment)
                    else -> Unit
                }
            }
        }
    }
}

class SplashViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session
    private var consumed = false

    init {
        viewModelScope.launch {
            delay(1100)
            _session.value = withTimeoutOrNull(8_000) {
                auth.session.first { it !is Session.Loading }
            } ?: Session.SignedOut
        }
    }

    fun consume(session: Session?): Session? {
        if (session == null || session is Session.Loading || consumed) return null
        consumed = true
        return session
    }
}
