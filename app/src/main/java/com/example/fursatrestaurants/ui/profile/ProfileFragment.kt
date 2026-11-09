package com.example.fursatrestaurants.ui.profile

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
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.databinding.FragmentProfileBinding
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.fursat
import com.example.fursatrestaurants.ui.common.goRoot
import com.example.fursatrestaurants.ui.common.snack
import com.example.fursatrestaurants.util.Validators
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ProfileFragment : Fragment(R.layout.fragment_profile) {
    private val viewModel: ProfileViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentProfileBinding.bind(view)
        binding.saveButton.setOnClickListener {
            val name = binding.nameInput.text?.toString().orEmpty()
            val phone = binding.phoneInput.text?.toString().orEmpty()
            val address = binding.addressInput.text?.toString().orEmpty()
            binding.nameLayout.error = if (Validators.isName(name)) null else getString(R.string.error_name)
            binding.phoneLayout.error = if (Validators.isPhone(phone)) null else getString(R.string.error_phone)
            binding.addressLayout.error = if (address.isBlank() || Validators.isAddress(address)) null else getString(R.string.error_address)
            if (binding.nameLayout.error != null || binding.phoneLayout.error != null || binding.addressLayout.error != null) return@setOnClickListener
            binding.saveButton.isEnabled = false
            viewModel.save(name, phone, address)
        }
        binding.ordersCard.setOnClickListener {
            val options = NavOptions.Builder()
                .setPopUpTo(R.id.homeFragment, false)
                .setLaunchSingleTop(true)
                .build()
            findNavController().navigate(R.id.ordersFragment, null, options)
        }
        binding.logoutButton.setOnClickListener {
            confirm(getString(R.string.logout_title), getString(R.string.logout_message), getString(R.string.logout)) {
                fursat().auth.logout()
                goRoot(R.id.otpFragment)
            }
        }
        collectStarted {
            launch {
                viewModel.user.collect { user ->
                    if (user == null) return@collect
                    binding.avatar.text = user.name.firstOrNull()?.uppercase() ?: "F"
                    binding.displayName.text = user.name
                    binding.displayEmail.text = user.email.ifBlank { "+91 ${user.phone}" }
                    if (!binding.nameInput.hasFocus()) binding.nameInput.setText(user.name)
                    if (!binding.phoneInput.hasFocus()) binding.phoneInput.setText(user.phone)
                    if (!binding.addressInput.hasFocus()) binding.addressInput.setText(user.address)
                }
            }
            launch {
                viewModel.events.collect { message ->
                    binding.saveButton.isEnabled = true
                    snack(message)
                }
            }
        }
    }
}

class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    val user = auth.session.map { (it as? Session.Ready)?.user }
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    fun save(name: String, phone: String, address: String) {
        viewModelScope.launch {
            val result = auth.updateProfile(name, phone, address)
            result.onSuccess { _events.emit("Saved") }
                .onFailure { _events.emit(it.message ?: "Could not save your profile") }
        }
    }
}
