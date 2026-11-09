package com.example.fursatrestaurants.ui.admin

import android.app.Application
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.fursatrestaurants.FursatApp
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.data.model.UserProfile
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.databinding.DialogAddStaffBinding
import com.example.fursatrestaurants.databinding.FragmentAdminListBinding
import com.example.fursatrestaurants.databinding.ItemPersonBinding
import com.example.fursatrestaurants.ui.common.Args
import com.example.fursatrestaurants.ui.common.back
import com.example.fursatrestaurants.ui.common.collectStarted
import com.example.fursatrestaurants.ui.common.confirm
import com.example.fursatrestaurants.ui.common.snack
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdminPeopleFragment : Fragment(R.layout.fragment_admin_list) {
    private val role: UserRole by lazy {
        runCatching { UserRole.valueOf(requireArguments().getString(Args.ROLE) ?: UserRole.CUSTOMER.name) }
            .getOrDefault(UserRole.CUSTOMER)
    }
    private val viewModel: AdminPeopleViewModel by viewModels {
        AdminPeopleViewModel.factory(requireActivity().application, role)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentAdminListBinding.bind(view)
        val staff = role == UserRole.STAFF
        binding.toolbar.back(getString(if (staff) R.string.manage_staff else R.string.manage_customers))
        binding.emptyText.text = getString(if (staff) R.string.no_staff else R.string.no_customers)
        binding.primaryButton.isVisible = staff
        binding.primaryButton.text = getString(R.string.add_staff)
        val adapter = PeopleAdapter(if (staff) getString(R.string.make_customer) else getString(R.string.make_staff)) { person ->
            val next = if (staff) UserRole.CUSTOMER else UserRole.STAFF
            val label = if (staff) getString(R.string.make_customer) else getString(R.string.make_staff)
            confirm(label, person.name, label) { viewModel.setRole(person.id, next) }
        }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        binding.primaryButton.setOnClickListener { showAddStaff() }
        collectStarted {
            launch {
                viewModel.people.collect { people ->
                    adapter.submitList(people)
                    binding.emptyText.isVisible = people.isEmpty()
                }
            }
            launch { viewModel.messages.collect { snack(it) } }
        }
    }

    private fun showAddStaff() {
        val form = DialogAddStaffBinding.inflate(layoutInflater)
        val firebase = viewModel.firebaseMode
        form.helpText.isVisible = firebase
        form.nameLayout.isVisible = !firebase
        form.phoneLayout.isVisible = !firebase
        form.passwordLayout.isVisible = !firebase
        if (firebase) form.emailLayout.hint = getString(R.string.staff_email_or_phone)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.add_staff)
            .setView(form.root)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                viewModel.addStaff(
                    form.nameInput.text?.toString().orEmpty(),
                    form.emailInput.text?.toString().orEmpty(),
                    form.phoneInput.text?.toString().orEmpty(),
                    form.passwordInput.text?.toString().orEmpty(),
                )
            }
            .show()
    }
}

class AdminPeopleViewModel(app: Application, private val role: UserRole) : AndroidViewModel(app) {
    private val auth = (app as FursatApp).container.auth
    val firebaseMode = auth.firebaseMode
    val people = auth.users.map { users -> users.filter { it.role == role } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages = _messages.asSharedFlow()

    fun setRole(userId: String, role: UserRole) {
        viewModelScope.launch {
            auth.setRole(userId, role)
                .onSuccess { _messages.emit("Role updated") }
                .onFailure { _messages.emit(it.message ?: "Could not update that account") }
        }
    }

    fun addStaff(name: String, identifier: String, phone: String, password: String) {
        viewModelScope.launch {
            auth.addStaff(name, identifier, phone, password)
                .onSuccess { _messages.emit("Staff access updated") }
                .onFailure { _messages.emit(it.message ?: "Could not add staff") }
        }
    }

    companion object {
        fun factory(app: Application, role: UserRole) = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return AdminPeopleViewModel(app, role) as T
            }
        }
    }
}

private class PeopleAdapter(
    private val action: String,
    private val onAction: (UserProfile) -> Unit,
) : ListAdapter<UserProfile, PeopleAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemPersonBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemPersonBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(person: UserProfile) {
            binding.name.text = person.name
            binding.contact.text = listOf(person.email, person.phone).filter { it.isNotBlank() }.joinToString(" · ")
            binding.address.isVisible = person.address.isNotBlank()
            binding.address.text = person.address
            binding.roleButton.text = action
            binding.roleButton.setOnClickListener { onAction(person) }
        }
    }

    companion object {
        val DIFF = object : DiffUtil.ItemCallback<UserProfile>() {
            override fun areItemsTheSame(oldItem: UserProfile, newItem: UserProfile) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: UserProfile, newItem: UserProfile) = oldItem == newItem
        }
    }
}
