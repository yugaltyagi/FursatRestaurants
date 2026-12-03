package com.example.fursatrestaurants.ui.auth

import android.app.Activity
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
import com.example.fursatrestaurants.data.repo.OtpEvent
import com.example.fursatrestaurants.data.repo.PhoneSignIn
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.databinding.FragmentOtpBinding
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.openRole
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Validators
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class OtpFragment : Fragment(R.layout.fragment_otp) {
    private val viewModel: OtpViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentOtpBinding.bind(view)
        binding.toolbar.back("")
        animateEntrance(binding)
        binding.staffLoginButton.setOnClickListener {
            findNavController().navigate(R.id.loginFragment)
        }
        binding.demoHint.isVisible = true
        binding.demoHint.text = getString(
            if (viewModel.demoMode) R.string.otp_demo_hint else R.string.otp_firebase_hint,
        )

        binding.sendButton.setOnClickListener { send(binding) }
        binding.phoneInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) send(binding)
            actionId == EditorInfo.IME_ACTION_DONE
        }
        binding.verifyButton.setOnClickListener { verify(binding) }
        binding.signupDobInput.setOnClickListener { pickDateOfBirth(binding) }
        binding.codeInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) verify(binding)
            actionId == EditorInfo.IME_ACTION_DONE
        }
        binding.resendButton.setOnClickListener {
            binding.codeInput.text = null
            viewModel.send(requireActivity(), viewModel.ui.value.phone, resend = true)
        }
        binding.changeButton.setOnClickListener {
            binding.codeInput.text = null
            binding.codeLayout.error = null
            viewModel.changeNumber()
        }
        binding.continueButton.setOnClickListener {
            val name = binding.nameInput.text?.toString().orEmpty()
            val city = binding.signupCityInput.text?.toString().orEmpty().trim()
            val state = binding.signupStateInput.text?.toString().orEmpty().trim()
            val area = binding.signupAreaInput.text?.toString().orEmpty().trim()
            val street = binding.signupStreetInput.text?.toString().orEmpty().trim()
            val dob = binding.signupDobInput.text?.toString().orEmpty().trim()
            binding.nameLayout.error = if (Validators.isName(name)) null else getString(R.string.error_name)
            binding.signupCityLayout.error = if (city.isNotBlank()) null else getString(R.string.required_field)
            binding.signupStateLayout.error = if (state.isNotBlank()) null else getString(R.string.required_field)
            binding.signupAreaLayout.error = if (area.isNotBlank()) null else getString(R.string.required_field)
            binding.signupStreetLayout.error = if (Validators.isAddress(street)) null else getString(R.string.error_address)
            binding.signupDobLayout.error = if (Regex("\\d{2}/\\d{2}/\\d{4}").matches(dob)) null else "Choose your date of birth"
            if (binding.nameLayout.error != null || binding.signupCityLayout.error != null || binding.signupStateLayout.error != null ||
                binding.signupAreaLayout.error != null || binding.signupStreetLayout.error != null || binding.signupDobLayout.error != null
            ) return@setOnClickListener
            viewModel.complete(
                name,
                DeliveryAddress(
                    id = java.util.UUID.randomUUID().toString(),
                    label = getString(R.string.address_home),
                    recipientName = name.trim(),
                    phone = viewModel.ui.value.phone,
                    streetAddress = street,
                    area = area,
                    city = city,
                    state = state,
                    isDefault = true,
                ),
                dob,
            )
        }

        collectStarted {
            launch {
                viewModel.ui.collect { ui ->
                    binding.progress.visibility = if (ui.loading) View.VISIBLE else View.INVISIBLE
                    binding.phoneGroup.isVisible = ui.step == OtpStep.PHONE
                    binding.codeGroup.isVisible = ui.step == OtpStep.CODE
                    binding.profileGroup.isVisible = ui.step == OtpStep.PROFILE
                    binding.sendButton.isEnabled = !ui.loading && ui.resendIn == 0
                    binding.sendButton.text = if (ui.resendIn > 0) {
                        getString(R.string.try_again_in, ui.resendIn)
                    } else {
                        getString(R.string.send_otp)
                    }
                    binding.verifyButton.isEnabled = !ui.loading
                    binding.continueButton.isEnabled = !ui.loading
                    binding.changeButton.isEnabled = !ui.loading
                    binding.resendButton.isEnabled = !ui.loading && ui.resendIn == 0
                    binding.resendButton.text = if (ui.resendIn > 0) {
                        getString(R.string.resend_in, ui.resendIn)
                    } else {
                        getString(R.string.resend_otp)
                    }
                    binding.sentTo.text = getString(R.string.otp_sent_to, displayPhone(ui.phone))
                    if (ui.step == OtpStep.PROFILE) {
                        binding.title.text = getString(R.string.otp_profile_title)
                        binding.subtitle.text = getString(R.string.otp_profile_subtitle, displayPhone(ui.phone))
                    } else {
                        binding.title.text = getString(R.string.otp_title)
                        binding.subtitle.text = getString(R.string.otp_subtitle)
                    }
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

    private fun send(binding: FragmentOtpBinding) {
        val phone = binding.phoneInput.text?.toString().orEmpty()
        binding.phoneLayout.error = if (Validators.isPhone(phone)) null else getString(R.string.error_mobile)
        if (binding.phoneLayout.error != null) return
        viewModel.send(requireActivity(), phone, resend = false)
    }

    private fun verify(binding: FragmentOtpBinding) {
        val code = binding.codeInput.text?.toString().orEmpty().trim()
        binding.codeLayout.error = if (Validators.isOtp(code)) null else getString(R.string.error_otp)
        if (binding.codeLayout.error != null) return
        viewModel.verify(code)
    }

    private fun pickDateOfBirth(binding: FragmentOtpBinding) {
        val today = java.util.Calendar.getInstance()
        android.app.DatePickerDialog(
            requireContext(),
            { _, year, month, day ->
                binding.signupDobInput.setText(String.format(java.util.Locale.US, "%02d/%02d/%04d", day, month + 1, year))
            },
            today.get(java.util.Calendar.YEAR) - 18,
            today.get(java.util.Calendar.MONTH),
            today.get(java.util.Calendar.DAY_OF_MONTH),
        ).apply { datePicker.maxDate = today.timeInMillis }.show()
    }

    private fun animateEntrance(binding: FragmentOtpBinding) {
        listOf<View>(binding.brandLogo, binding.title, binding.subtitle, binding.phoneGroup).forEachIndexed { index, item ->
            item.alpha = 0f
            item.translationY = 16f
            item.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(index * 65L)
                .setDuration(360L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun displayPhone(phone: String): String =
        if (phone.length == 10) "+91 ${phone.take(5)} ${phone.drop(5)}" else phone
}

enum class OtpStep { PHONE, CODE, PROFILE }

data class OtpUi(
    val step: OtpStep = OtpStep.PHONE,
    val phone: String = "",
    val loading: Boolean = false,
    val resendIn: Int = 0,
)

class OtpViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    val demoMode = !auth.firebaseMode
    private val _ui = MutableStateFlow(OtpUi())
    val ui = _ui.asStateFlow()
    private val _events = MutableSharedFlow<AuthEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()
    private var cooldown: Job? = null
    private var sendWatchdog: Job? = null

    init {
        viewModelScope.launch {
            auth.otpEvents.collect { event ->
                sendWatchdog?.cancel()
                when (event) {
                    is OtpEvent.CodeSent -> {
                        _ui.update { it.copy(step = OtpStep.CODE, phone = event.phone, loading = false) }
                        startCooldown()
                    }
                    is OtpEvent.AutoVerified -> finish(event.result)
                    is OtpEvent.Failed -> {
                        _ui.update { it.copy(loading = false) }
                        if (event.rateLimited) startCooldown(RATE_LIMIT_COOLDOWN_SECONDS)
                        _events.emit(AuthEvent.Message(event.message))
                    }
                }
            }
        }
    }

    fun send(activity: Activity, rawPhone: String, resend: Boolean) {
        val state = _ui.value
        if (state.loading) return
        val phone = Validators.normalizePhone(rawPhone)
        if (state.resendIn > 0) {
            _events.tryEmit(AuthEvent.Message("Please wait ${state.resendIn}s before requesting another code"))
            return
        }
        _ui.update { it.copy(loading = true, phone = phone) }
        sendWatchdog?.cancel()
        sendWatchdog = viewModelScope.launch {
            delay(SEND_TIMEOUT_MS)
            if (_ui.value.loading) {
                _ui.update { it.copy(loading = false) }
                _events.emit(AuthEvent.Message("We could not reach the verification service. Check your connection and try again."))
            }
        }
        auth.requestOtp(activity, phone, resend)
    }

    fun verify(code: String) {
        if (_ui.value.loading || _ui.value.step != OtpStep.CODE) return
        _ui.update { it.copy(loading = true) }
        viewModelScope.launch {
            auth.verifyOtp(code)
                .onSuccess { finish(it) }
                .onFailure { error ->
                    _ui.update { it.copy(loading = false) }
                    _events.emit(AuthEvent.Message(error.message ?: "Verification failed"))
                }
        }
    }

    fun complete(name: String, address: DeliveryAddress, dateOfBirth: String) {
        if (_ui.value.loading || _ui.value.step != OtpStep.PROFILE) return
        _ui.update { it.copy(loading = true) }
        viewModelScope.launch {
            auth.completePhoneProfile(name, "", address, dateOfBirth)
                .onSuccess { user ->
                    _ui.update { it.copy(loading = false) }
                    _events.emit(AuthEvent.SignedIn(user.role))
                }
                .onFailure { error ->
                    _ui.update { it.copy(loading = false) }
                    _events.emit(AuthEvent.Message(error.message ?: "Could not save your profile"))
                }
        }
    }

    fun changeNumber() {
        if (_ui.value.loading) return
        _ui.update { it.copy(step = OtpStep.PHONE) }
    }

    private suspend fun finish(result: PhoneSignIn) {
        cooldown?.cancel()
        when (result) {
            is PhoneSignIn.Existing -> {
                _ui.update { it.copy(loading = false, resendIn = 0) }
                _events.emit(AuthEvent.SignedIn(result.user.role))
            }
            is PhoneSignIn.NewUser -> {
                _ui.update { it.copy(step = OtpStep.PROFILE, phone = result.phone, loading = false, resendIn = 0) }
            }
        }
    }

    private fun startCooldown(secondsTotal: Int = RESEND_SECONDS) {
        cooldown?.cancel()
        cooldown = viewModelScope.launch {
            for (seconds in secondsTotal downTo 1) {
                _ui.update { it.copy(resendIn = seconds) }
                delay(1_000)
            }
            _ui.update { it.copy(resendIn = 0) }
        }
    }

    companion object {
        const val RESEND_SECONDS = 30
        const val RATE_LIMIT_COOLDOWN_SECONDS = 60
        const val SEND_TIMEOUT_MS = 90_000L
    }
}
