//package com.example.fursatrestaurants.data.repo
//
//import android.app.Activity
//import com.example.fursatrestaurants.data.local.DemoAccounts
//import com.example.fursatrestaurants.data.local.LocalStore
//import com.example.fursatrestaurants.data.local.Passwords
//import com.example.fursatrestaurants.data.local.toMap
//import com.example.fursatrestaurants.data.local.toUserOrNull
//import com.example.fursatrestaurants.data.model.Session
//import com.example.fursatrestaurants.data.model.UserProfile
//import com.example.fursatrestaurants.data.model.UserRole
//import com.example.fursatrestaurants.util.Validators
//import com.google.firebase.FirebaseException
//import com.google.firebase.FirebaseNetworkException
//import com.google.firebase.FirebaseTooManyRequestsException
//import com.google.firebase.auth.FirebaseAuth
//import com.google.firebase.auth.FirebaseAuthException
//import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
//import com.google.firebase.auth.FirebaseAuthInvalidUserException
//import com.google.firebase.auth.PhoneAuthCredential
//import com.google.firebase.auth.PhoneAuthOptions
//import com.google.firebase.auth.PhoneAuthProvider
//import com.google.firebase.firestore.FirebaseFirestore
//import com.google.firebase.firestore.FirebaseFirestoreException
//import com.google.firebase.firestore.ListenerRegistration
//import kotlinx.coroutines.CoroutineScope
//import kotlinx.coroutines.delay
//import kotlinx.coroutines.flow.MutableSharedFlow
//import kotlinx.coroutines.flow.MutableStateFlow
//import kotlinx.coroutines.flow.SharedFlow
//import kotlinx.coroutines.flow.StateFlow
//import kotlinx.coroutines.flow.asSharedFlow
//import kotlinx.coroutines.flow.asStateFlow
//import kotlinx.coroutines.launch
//import kotlinx.coroutines.TimeoutCancellationException
//import java.util.UUID
//import java.util.concurrent.TimeUnit
//import java.util.concurrent.atomic.AtomicInteger
//
///** Result of a successful phone verification. */
//sealed interface PhoneSignIn {
//    data class Existing(val user: UserProfile) : PhoneSignIn
//
//    /** The phone is verified but has no profile yet; collect a name before finishing. */
//    data class NewUser(val phone: String) : PhoneSignIn
//}
//
//sealed interface OtpEvent {
//    data class CodeSent(val phone: String) : OtpEvent
//
//    /** Android verified the SMS automatically, so no code entry is needed. */
//    data class AutoVerified(val result: PhoneSignIn) : OtpEvent
//
//    data class Failed(val message: String) : OtpEvent
//}
//
//class AuthRepository(
//    private val store: LocalStore,
//    private val scope: CoroutineScope,
//    private val clock: () -> Long = System::currentTimeMillis,
//) {
//    private val firebaseAuth: FirebaseAuth? = if (FirebaseGate.ready) FirebaseAuth.getInstance() else null
//    private val firestore: FirebaseFirestore? = if (FirebaseGate.ready) FirebaseFirestore.getInstance() else null
//    private val profileEpoch = AtomicInteger()
//    private var usersListener: ListenerRegistration? = null
//    private var listenedAdminId: String? = null
//
//    private var verificationId: String? = null
//    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
//    private var otpPhone: String? = null
//    private var localOtpExpiresAt = 0L
//    private var verifiedNewPhone: String? = null
//
//    private val _session = MutableStateFlow<Session>(Session.Loading)
//    val session: StateFlow<Session> = _session.asStateFlow()
//
//    private val _users = MutableStateFlow<List<UserProfile>>(emptyList())
//    val users: StateFlow<List<UserProfile>> = _users.asStateFlow()
//
//    private val _otpEvents = MutableSharedFlow<OtpEvent>(extraBufferCapacity = 8)
//    val otpEvents: SharedFlow<OtpEvent> = _otpEvents.asSharedFlow()
//
//    val firebaseMode: Boolean get() = FirebaseGate.ready
//
//    init {
//        if (!FirebaseGate.ready) {
//            refreshLocalUsers()
//            val saved = store.users().find { it.id == store.sessionUserId() }
//            _session.value = if (saved == null) Session.SignedOut else Session.Ready(saved)
//        } else {
//            firebaseAuth?.addAuthStateListener { auth ->
//                val current = auth.currentUser
//                if (current == null) {
//                    _session.value = Session.SignedOut
//                    return@addAuthStateListener
//                }
//                scope.launch { loadRemoteProfile(current.uid) }
//            }
//            scope.launch {
//                session.collect { state ->
//                    val admin = (state as? Session.Ready)?.user?.takeIf { it.role == UserRole.ADMIN }
//                    if (admin == null) {
//                        usersListener?.remove()
//                        usersListener = null
//                        listenedAdminId = null
//                        return@collect
//                    }
//                    if (listenedAdminId == admin.id) return@collect
//                    listenedAdminId = admin.id
//                    usersListener?.remove()
//                    usersListener = firestore?.collection("users")?.addSnapshotListener { snap, _ ->
//                        val list = snap?.documents?.mapNotNull { it.toUserOrNull() }.orEmpty()
//                        if (list.isNotEmpty()) _users.value = list
//                    }
//                }
//            }
//        }
//    }
//
//    fun current(): UserProfile? = (session.value as? Session.Ready)?.user
//
//    suspend fun login(identifier: String, password: String): Result<UserProfile> {
//        val id = identifier.trim()
//        if (!Validators.isEmail(id) || !Validators.isPassword(password)) {
//            return Result.failure(IllegalArgumentException("Enter a valid staff or admin email and password"))
//        }
//        val result = if (FirebaseGate.ready) loginFirebase(id, password) else loginLocal(id, password)
//        return result.mapCatching { profile ->
//            if (profile.role == UserRole.CUSTOMER) {
//                logout()
//                throw IllegalArgumentException("Customers must sign in with their mobile number and OTP")
//            }
//            profile
//        }
//    }
//
//    /**
//     * Starts phone verification. Results arrive on [otpEvents]. The activity is only used by
//     * Firebase for its reCAPTCHA fallback and is not retained here.
//     */
//    fun requestOtp(activity: Activity, rawPhone: String, resend: Boolean) {
//        val phone = Validators.normalizePhone(rawPhone)
//        if (!Validators.isPhone(phone)) {
//            _otpEvents.tryEmit(OtpEvent.Failed("Enter a valid 10-digit mobile number"))
//            return
//        }
//        val auth = firebaseAuth
//        if (auth == null) {
//            scope.launch {
//                delay(LOCAL_SEND_DELAY_MS)
//                otpPhone = phone
//                localOtpExpiresAt = clock() + OTP_VALID_MS
//                _otpEvents.emit(OtpEvent.CodeSent(phone))
//            }
//            return
//        }
//        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
//            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
//                scope.launch {
//                    signInWithPhoneCredential(credential, phone)
//                        .onSuccess { _otpEvents.emit(OtpEvent.AutoVerified(it)) }
//                        .onFailure { _otpEvents.emit(OtpEvent.Failed(it.message ?: "Verification failed")) }
//                }
//            }
//
//            override fun onVerificationFailed(error: FirebaseException) {
//                _otpEvents.tryEmit(OtpEvent.Failed(describe(error, "Could not send the code")))
//            }
//
//            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
//                verificationId = id
//                resendToken = token
//                otpPhone = phone
//                _otpEvents.tryEmit(OtpEvent.CodeSent(phone))
//            }
//        }
//        val builder = PhoneAuthOptions.newBuilder(auth)
//            .setPhoneNumber(Validators.toE164(phone))
//            .setTimeout(OTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
//            .setActivity(activity)
//            .setCallbacks(callbacks)
//        val token = resendToken
//        if (resend && token != null && otpPhone == phone) builder.setForceResendingToken(token)
//        try {
//            PhoneAuthProvider.verifyPhoneNumber(builder.build())
//        } catch (error: Exception) {
//            _otpEvents.tryEmit(OtpEvent.Failed(describe(error, "Could not send the code")))
//        }
//    }
//
//    suspend fun verifyOtp(code: String): Result<PhoneSignIn> {
//        val phone = otpPhone ?: return Result.failure(IllegalStateException("Request a code first"))
//        val clean = code.trim()
//        if (!Validators.isOtp(clean)) {
//            return Result.failure(IllegalArgumentException("Enter the 6-digit code"))
//        }
//        if (!FirebaseGate.ready) return verifyLocalOtp(phone, clean)
//        val id = verificationId ?: return Result.failure(IllegalStateException("This code has expired. Request a new one."))
//        val credential = try {
//            PhoneAuthProvider.getCredential(id, clean)
//        } catch (error: Exception) {
//            return Result.failure(IllegalArgumentException(describe(error, "Incorrect code")))
//        }
//        return signInWithPhoneCredential(credential, phone)
//    }
//
//    /** Finishes sign-up for a verified phone number that has no profile yet. */
//    suspend fun completePhoneProfile(name: String, email: String): Result<UserProfile> {
//        val cleanName = name.trim()
//        val cleanEmail = email.trim().lowercase()
//        if (!Validators.isName(cleanName)) return Result.failure(IllegalArgumentException("Enter your name"))
//        if (cleanEmail.isNotEmpty() && !Validators.isEmail(cleanEmail)) return Result.failure(IllegalArgumentException("Enter a valid email or leave it blank"))
//        val phone = verifiedNewPhone ?: return Result.failure(IllegalStateException("Verify your phone number again"))
//        if (!FirebaseGate.ready) {
//            val users = store.users()
//            if (users.any { it.phone == phone }) {
//                return Result.failure(IllegalArgumentException("An account with this phone already exists"))
//            }
//            if (cleanEmail.isNotEmpty() && users.any { it.email.equals(cleanEmail, true) }) {
//                return Result.failure(IllegalArgumentException("An account with this email already exists"))
//            }
//            val user = UserProfile(UUID.randomUUID().toString(), cleanName, cleanEmail, phone, "", UserRole.CUSTOMER)
//            store.saveUsers(users + user)
//            refreshLocalUsers()
//            verifiedNewPhone = null
//            publish(user)
//            return Result.success(user)
//        }
//        val uid = firebaseAuth?.currentUser?.uid
//            ?: return Result.failure(IllegalStateException("Verify your phone number again"))
//        val profile = UserProfile(uid, cleanName, cleanEmail, phone, "", UserRole.CUSTOMER)
//        return try {
//            profileEpoch.incrementAndGet()
//            firestore?.collection("users")?.document(uid)?.set(profile.toMap())?.remote()
//            verifiedNewPhone = null
//            publish(profile, profileEpoch.incrementAndGet())
//            Result.success(profile)
//        } catch (error: Exception) {
//            Result.failure(IllegalStateException(describe(error, "Could not save your profile")))
//        }
//    }
//
//    fun logout() {
//        firebaseAuth?.signOut()
//        store.setSession(null)
//        clearOtp()
//        profileEpoch.incrementAndGet()
//        _session.value = Session.SignedOut
//    }
//
//    suspend fun updateProfile(name: String, phone: String, address: String): Result<UserProfile> {
//        val current = current() ?: return Result.failure(IllegalArgumentException("Sign in required"))
//        val cleanName = name.trim()
//        val cleanPhone = Validators.normalizePhone(phone)
//        val cleanAddress = address.trim()
//        if (!Validators.isName(cleanName) || !Validators.isPhone(phone)) {
//            return Result.failure(IllegalArgumentException("Enter a name and a valid phone number"))
//        }
//        if (cleanAddress.isNotEmpty() && cleanAddress.length < 8) {
//            return Result.failure(IllegalArgumentException("Enter a fuller address"))
//        }
//        val updated = current.copy(name = cleanName, phone = cleanPhone, address = cleanAddress)
//        if (FirebaseGate.ready) {
//            try {
//                firestore?.collection("users")?.document(current.id)?.set(updated.toMap())?.remote()
//            } catch (error: Exception) {
//                return Result.failure(IllegalStateException(describe(error, "Could not save your profile")))
//            }
//        } else {
//            val others = store.users().filter { it.id != current.id }
//            if (others.any { it.phone == cleanPhone }) {
//                return Result.failure(IllegalArgumentException("That phone number is already in use"))
//            }
//            store.saveUsers(others + updated)
//            refreshLocalUsers()
//        }
//        publish(updated)
//        return Result.success(updated)
//    }
//
//    /**
//     * Sample-data mode creates the staff account directly. Firebase mode promotes an account that
//     * already exists (found by email or phone), because creating a user would sign the admin out.
//     */
//    suspend fun addStaff(name: String, identifier: String, phone: String, password: String): Result<UserProfile> {
//        if (current()?.role != UserRole.ADMIN) {
//            return Result.failure(IllegalArgumentException("Not allowed"))
//        }
//        val cleanId = identifier.trim().lowercase()
//        if (FirebaseGate.ready) {
//            if (!Validators.isIdentifier(cleanId)) {
//                return Result.failure(IllegalArgumentException("Enter the email or phone the person signed up with"))
//            }
//            return promote(cleanId, UserRole.STAFF)
//        }
//        if (!Validators.isEmail(cleanId)) {
//            return Result.failure(IllegalArgumentException("Enter a valid email"))
//        }
//        val cleanName = name.trim()
//        val cleanPhone = Validators.normalizePhone(phone)
//        if (!Validators.isName(cleanName) || !Validators.isPhone(phone) || !Validators.isPassword(password)) {
//            return Result.failure(IllegalArgumentException("Name, phone, and a 6-character password are required"))
//        }
//        val users = store.users()
//        if (users.any { it.email.equals(cleanId, true) }) {
//            return Result.failure(IllegalArgumentException("An account with this email already exists"))
//        }
//        if (users.any { it.phone == cleanPhone }) {
//            return Result.failure(IllegalArgumentException("An account with this phone already exists"))
//        }
//        val user = UserProfile(UUID.randomUUID().toString(), cleanName, cleanId, cleanPhone, "", UserRole.STAFF)
//        store.saveUsers(users + user)
//        store.savePassword(cleanId, Passwords.hash(password))
//        refreshLocalUsers()
//        return Result.success(user)
//    }
//
//    suspend fun setRole(userId: String, role: UserRole): Result<Unit> {
//        if (current()?.role != UserRole.ADMIN) {
//            return Result.failure(IllegalArgumentException("Not allowed"))
//        }
//        if (userId == current()?.id) {
//            return Result.failure(IllegalArgumentException("You can't change your own role here"))
//        }
//        if (FirebaseGate.ready) {
//            return try {
//                firestore?.collection("users")?.document(userId)?.update("role", role.name)?.remote()
//                _users.value = _users.value.map { if (it.id == userId) it.copy(role = role) else it }
//                Result.success(Unit)
//            } catch (error: Exception) {
//                Result.failure(IllegalStateException(describe(error, "Could not update that account")))
//            }
//        }
//        val users = store.users()
//        if (users.none { it.id == userId }) {
//            return Result.failure(IllegalArgumentException("Account not found"))
//        }
//        store.saveUsers(users.map { if (it.id == userId) it.copy(role = role) else it })
//        refreshLocalUsers()
//        return Result.success(Unit)
//    }
//
//    private fun verifyLocalOtp(phone: String, code: String): Result<PhoneSignIn> {
//        if (localOtpExpiresAt == 0L || clock() > localOtpExpiresAt) {
//            return Result.failure(IllegalArgumentException("This code has expired. Request a new one."))
//        }
//        if (code != DemoAccounts.DEMO_OTP) {
//            return Result.failure(IllegalArgumentException("Incorrect code. Use the development OTP 123456."))
//        }
//        clearOtp()
//        val user = store.users().find { it.phone == phone }
//        if (user == null) {
//            verifiedNewPhone = phone
//            return Result.success(PhoneSignIn.NewUser(phone))
//        }
//        publish(user)
//        return Result.success(PhoneSignIn.Existing(user))
//    }
//
//    private suspend fun signInWithPhoneCredential(credential: PhoneAuthCredential, phone: String): Result<PhoneSignIn> {
//        val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Phone sign-in is unavailable"))
//        return try {
//            profileEpoch.incrementAndGet()
//            val signedIn = auth.signInWithCredential(credential).remote()
//            val uid = signedIn.user?.uid ?: return Result.failure(IllegalStateException("Verification failed"))
//            clearOtp()
//            val resolved = signInFromVerifiedUid(uid, phone)
//            resolved.onSuccess { signIn ->
//                if (signIn is PhoneSignIn.Existing) {
//                    publish(signIn.user, profileEpoch.incrementAndGet())
//                }
//            }.onFailure {
//                if (auth.currentUser != null) auth.signOut()
//            }
//            resolved
//        } catch (error: Exception) {
//            if (auth.currentUser != null) auth.signOut()
//            Result.failure(IllegalArgumentException(describe(error, "Verification failed")))
//        }
//    }
//
//    /**
//     * OTP success is not enough for kitchen or admin access. The Firestore profile for this
//     * Firebase UID (or a pre-authorized phone) must already carry STAFF or ADMIN.
//     * Unknown numbers may only become CUSTOMER after the caller collects a name.
//     */
//    private suspend fun signInFromVerifiedUid(uid: String, phone: String): Result<PhoneSignIn> {
//        val snapshot = firestore?.collection("users")?.document(uid)?.get()?.remote()
//        val byUid = snapshot?.toUserOrNull()
//        if (snapshot?.exists() == true && byUid == null) {
//            return Result.failure(IllegalStateException("Your account profile is incomplete or has an invalid role. Contact support."))
//        }
//        if (byUid != null) {
//            return Result.success(PhoneSignIn.Existing(byUid))
//        }
//        val byPhone = firestore?.collection("users")
//            ?.whereEqualTo("phone", phone)
//            ?.limit(1)
//            ?.get()
//            ?.remote()
//            ?.documents
//            ?.firstOrNull()
//            ?.toUserOrNull()
//        if (byPhone != null) {
//            if (byPhone.role == UserRole.STAFF || byPhone.role == UserRole.ADMIN) {
//                val linked = byPhone.copy(id = uid, phone = phone)
//                firestore?.collection("users")?.document(uid)?.set(linked.toMap())?.remote()
//                return Result.success(PhoneSignIn.Existing(linked))
//            }
//            return Result.failure(IllegalStateException("This number is already registered. Contact support."))
//        }
//        verifiedNewPhone = phone
//        return Result.success(PhoneSignIn.NewUser(phone))
//    }
//
//    private fun clearOtp() {
//        verificationId = null
//        resendToken = null
//        otpPhone = null
//        localOtpExpiresAt = 0L
//    }
//
//    private fun loginLocal(identifier: String, password: String): Result<UserProfile> {
//        val phone = Validators.normalizePhone(identifier)
//        val email = identifier.trim().lowercase()
//        val user = store.users().find { profile ->
//            profile.email.equals(email, true) || (phone.length == 10 && profile.phone == phone)
//        } ?: return Result.failure(IllegalArgumentException("Incorrect email/phone or password"))
//        if (user.role == UserRole.CUSTOMER) {
//            return Result.failure(IllegalArgumentException("Customers must sign in with their mobile number and OTP"))
//        }
//        val hash = store.passwordHash(user.email)
//        if (hash == null || hash != Passwords.hash(password)) {
//            return Result.failure(IllegalArgumentException("Incorrect email/phone or password"))
//        }
//        publish(user)
//        return Result.success(user)
//    }
//
//    private suspend fun loginFirebase(identifier: String, password: String): Result<UserProfile> {
//        if (!Validators.isEmail(identifier)) {
//            return Result.failure(IllegalArgumentException("Use \"Continue with phone OTP\" to sign in with a phone number"))
//        }
//        val email = identifier.trim().lowercase()
//        return try {
//            val result = firebaseAuth?.signInWithEmailAndPassword(email, password)?.remote()
//            val uid = result?.user?.uid ?: return Result.failure(IllegalArgumentException("Sign in failed"))
//            val profile = try {
//                fetchOrCreate(uid, email)
//            } catch (error: Exception) {
//                firebaseAuth?.signOut()
//                return Result.failure(IllegalStateException(describe(error, "Could not load your profile")))
//            }
//            publish(profile)
//            Result.success(profile)
//        } catch (_: FirebaseAuthInvalidUserException) {
//            Result.failure(IllegalArgumentException("No account found for that email"))
//        } catch (_: FirebaseAuthInvalidCredentialsException) {
//            Result.failure(IllegalArgumentException("Incorrect email or password"))
//        } catch (error: Exception) {
//            Result.failure(IllegalArgumentException(describe(error, "Sign in failed")))
//        }
//    }
//
//    private suspend fun promote(identifier: String, role: UserRole): Result<UserProfile> {
//        val field = if (Validators.isEmail(identifier)) "email" else "phone"
//        val value = if (field == "email") identifier else Validators.normalizePhone(identifier)
//        val snap = try {
//            firestore?.collection("users")?.whereEqualTo(field, value)?.limit(1)?.get()?.remote()
//        } catch (error: Exception) {
//            return Result.failure(IllegalStateException(describe(error, "Could not find that account")))
//        }
//        val doc = snap?.documents?.firstOrNull()
//            ?: return Result.failure(IllegalArgumentException("No account uses that $field yet. Ask them to sign up first."))
//        if (doc.id == current()?.id) {
//            return Result.failure(IllegalArgumentException("You can't change your own role here"))
//        }
//        return try {
//            firestore?.collection("users")?.document(doc.id)?.update("role", role.name)?.remote()
//            val user = doc.toUserOrNull()?.copy(role = role)
//                ?: return Result.failure(IllegalStateException("Could not read that account"))
//            _users.value = (_users.value.filter { it.id != user.id } + user)
//            Result.success(user)
//        } catch (error: Exception) {
//            Result.failure(IllegalStateException(describe(error, "Could not update that account")))
//        }
//    }
//
//    private suspend fun loadRemoteProfile(uid: String) {
//        val epoch = profileEpoch.get()
//        val existing = try {
//            firestore?.collection("users")?.document(uid)?.get()?.remote()?.toUserOrNull()
//        } catch (_: Exception) {
//            null
//        }
//        if (epoch != profileEpoch.get()) return
//        if (existing == null) {
//            if (_session.value is Session.Loading) _session.value = Session.SignedOut
//            return
//        }
//        publish(existing, epoch)
//    }
//
//    private suspend fun fetchOrCreate(uid: String, email: String): UserProfile {
//        val existing = firestore?.collection("users")?.document(uid)?.get()?.remote()?.toUserOrNull()
//        if (existing != null) return existing
//        val created = UserProfile(
//            id = uid,
//            name = email.substringBefore("@").replaceFirstChar { it.uppercase() },
//            email = email,
//            phone = "",
//            address = "",
//            role = UserRole.CUSTOMER,
//        )
//        firestore?.collection("users")?.document(uid)?.set(created.toMap())?.remote()
//        return created
//    }
//
//    private fun publish(profile: UserProfile, epoch: Int = profileEpoch.incrementAndGet()) {
//        if (epoch < profileEpoch.get()) return
//        _session.value = Session.Ready(profile)
//        if (!FirebaseGate.ready) {
//            store.setSession(profile.id)
//        }
//    }
//
//    private fun refreshLocalUsers() {
//        _users.value = store.users()
//    }
//
//    private fun describe(error: Throwable, fallback: String): String = when {
//        error is FirebaseNetworkException -> NO_NETWORK
//        error is TimeoutCancellationException -> "The server did not respond. Check your connection and try again."
//        error is FirebaseFirestoreException && error.code == FirebaseFirestoreException.Code.UNAVAILABLE -> NO_NETWORK
//        error is FirebaseTooManyRequestsException -> "Too many attempts. Please wait a while and try again."
//        error is FirebaseAuthInvalidCredentialsException -> when (error.errorCode) {
//            "ERROR_INVALID_VERIFICATION_CODE" -> "Incorrect code. Check the SMS and try again."
//            "ERROR_SESSION_EXPIRED" -> "This code has expired. Request a new one."
//            "ERROR_INVALID_PHONE_NUMBER" -> "That phone number is not valid."
//            else -> error.message ?: fallback
//        }
//        error is FirebaseAuthException && error.message.orEmpty().contains("region", ignoreCase = true) ->
//            SMS_REGION_BLOCKED
//        error is FirebaseAuthException && error.message.orEmpty().contains("certificate hash", ignoreCase = true) ->
//            "Firebase could not verify this app. Add this app's SHA-1 and SHA-256 signing fingerprints in Firebase project settings."
//        error is FirebaseAuthException && error.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
//            "Phone sign-in is not enabled in Firebase Authentication. Enable the Phone provider and allowed SMS regions."
//        error is FirebaseAuthException && error.errorCode == "ERROR_QUOTA_EXCEEDED" ->
//            "We have sent too many codes for now. Please try again later."
//        else -> error.message ?: fallback
//    }
//
//    companion object {
//        const val OTP_TIMEOUT_SECONDS = 60L
//        const val OTP_VALID_MS = 5 * 60 * 1000L
//        const val LOCAL_SEND_DELAY_MS = 600L
//        private const val NO_NETWORK = "No internet connection. Check your network and try again."
//        private const val SMS_REGION_BLOCKED =
//            "Firebase is not allowing SMS to this country yet. Enable India in Authentication → Settings → SMS region policy. For development, add a test phone number under Authentication → Sign-in method → Phone (Phone numbers for testing) instead of waiting for real SMS."
//    }
//}


package com.example.fursatrestaurants.data.repo

import android.app.Activity
import com.example.fursatrestaurants.data.local.DemoAccounts
import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.local.Passwords
import com.example.fursatrestaurants.data.local.toMap
import com.example.fursatrestaurants.data.local.toUserOrNull
import com.example.fursatrestaurants.data.model.DeliveryAddress
import com.example.fursatrestaurants.data.model.Session
import com.example.fursatrestaurants.data.model.UserProfile
import com.example.fursatrestaurants.data.model.UserRole
import com.example.fursatrestaurants.util.Validators
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.TimeoutCancellationException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

sealed interface PhoneSignIn {
    data class Existing(val user: UserProfile) : PhoneSignIn
    data class NewUser(val phone: String) : PhoneSignIn
}

sealed interface OtpEvent {
    data class CodeSent(val phone: String) : OtpEvent
    data class AutoVerified(val result: PhoneSignIn) : OtpEvent
    data class Failed(val message: String, val rateLimited: Boolean = false) : OtpEvent
}

class AuthRepository(
    private val store: LocalStore,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val firebaseAuth: FirebaseAuth? =
        if (FirebaseGate.ready) FirebaseAuth.getInstance() else null

    private val firestore: FirebaseFirestore? =
        if (FirebaseGate.ready) FirebaseFirestore.getInstance() else null

    private val profileEpoch = AtomicInteger()
    private var usersListener: ListenerRegistration? = null
    private var listenedAdminId: String? = null

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var otpPhone: String? = null
    private var localOtpExpiresAt = 0L
    private var verifiedNewPhone: String? = null

    private val _session = MutableStateFlow<Session>(Session.Loading)
    val session: StateFlow<Session> = _session.asStateFlow()

    private val _users = MutableStateFlow<List<UserProfile>>(emptyList())
    val users: StateFlow<List<UserProfile>> = _users.asStateFlow()

    private val _otpEvents = MutableSharedFlow<OtpEvent>(extraBufferCapacity = 8)
    val otpEvents: SharedFlow<OtpEvent> = _otpEvents.asSharedFlow()

    val firebaseMode: Boolean
        get() = FirebaseGate.ready

    init {
        if (!FirebaseGate.ready) {
            refreshLocalUsers()

            val saved = store.users().find {
                it.id == store.sessionUserId()
            }

            _session.value = if (saved == null) {
                Session.SignedOut
            } else {
                Session.Ready(saved)
            }
        } else {
            firebaseAuth?.addAuthStateListener { auth ->
                val current = auth.currentUser

                if (current == null) {
                    _session.value = Session.SignedOut
                    return@addAuthStateListener
                }

                scope.launch {
                    loadRemoteProfile(current.uid)
                }
            }

            scope.launch {
                session.collect { state ->
                    val admin = (state as? Session.Ready)
                        ?.user
                        ?.takeIf { it.role == UserRole.ADMIN }

                    if (admin == null) {
                        usersListener?.remove()
                        usersListener = null
                        listenedAdminId = null
                        return@collect
                    }

                    if (listenedAdminId == admin.id) return@collect

                    listenedAdminId = admin.id
                    usersListener?.remove()

                    usersListener = firestore
                        ?.collection("users")
                        ?.addSnapshotListener { snap, _ ->
                            val list = snap?.documents
                                ?.mapNotNull { it.toUserOrNull() }
                                .orEmpty()

                            if (list.isNotEmpty()) {
                                _users.value = list
                            }
                        }
                }
            }
        }
    }

    fun current(): UserProfile? =
        (session.value as? Session.Ready)?.user

    suspend fun registerCustomerWithEmail(
        email: String,
        password: String,
    ): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        if (!Validators.isEmail(cleanEmail)) return Result.failure(IllegalArgumentException("Enter a valid email"))
        if (!Validators.isPassword(password)) return Result.failure(IllegalArgumentException("Password must be at least 6 characters"))
        val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Email signup requires Firebase. Connect the app to Firebase and try again."))

        return try {
            val created = auth.createUserWithEmailAndPassword(cleanEmail, password).remote().user
                ?: return Result.failure(IllegalStateException("Could not create the account"))
            val profile = UserProfile(
                id = created.uid,
                name = "",
                email = cleanEmail,
                phone = "",
                address = "",
                role = UserRole.CUSTOMER,
                profileSetupComplete = false,
            )
            firestore?.collection("users")?.document(created.uid)?.set(profile.toMap())?.remote()
            created.sendEmailVerification().remote()
            auth.signOut()
            Result.success(Unit)
        } catch (error: Exception) {
            auth.signOut()
            val message = when {
                error is FirebaseAuthException && error.errorCode == "ERROR_EMAIL_ALREADY_IN_USE" ->
                    "An account already uses this email. Sign in instead."
                error is FirebaseAuthException && error.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
                    "Email and password signup is disabled in Firebase Authentication. Enable the Email/Password provider."
                else -> describe(error, "Could not create your account")
            }
            Result.failure(IllegalStateException(message, error))
        }
    }

    suspend fun completeCustomerProfile(
        name: String,
        phone: String,
        email: String,
        dateOfBirth: String,
        deliveryAddress: DeliveryAddress,
    ): Result<UserProfile> {
        val current = current()?.takeIf { it.role == UserRole.CUSTOMER }
            ?: return Result.failure(IllegalStateException("Sign in to finish setting up your account"))
        val cleanName = name.trim()
        val cleanPhone = Validators.normalizePhone(phone)
        val cleanEmail = email.trim().lowercase()
        if (!Validators.isName(cleanName)) return Result.failure(IllegalArgumentException("Enter your full name"))
        if (current.phone.isNotBlank()) {
            if (cleanEmail.isNotBlank() && !Validators.isEmail(cleanEmail)) return Result.failure(IllegalArgumentException("Enter a valid email address"))
        } else if (!Validators.isPhone(cleanPhone)) return Result.failure(IllegalArgumentException("Enter a valid 10-digit phone number"))
        if (!Regex("\\d{2}/\\d{2}/\\d{4}").matches(dateOfBirth)) {
            return Result.failure(IllegalArgumentException("Choose your date of birth"))
        }
        val address = deliveryAddress.copy(
            recipientName = cleanName,
            phone = cleanPhone,
            label = deliveryAddress.label.ifBlank { "Home" },
            isDefault = true,
        )
        if (address.city.isBlank() || address.state.isBlank() || address.area.isBlank() ||
            !Validators.isAddress(address.formattedAddress)
        ) return Result.failure(IllegalArgumentException("Enter your city, area, and complete delivery address"))
        if (address.latitude == null || address.longitude == null) {
            return Result.failure(IllegalArgumentException("Select your delivery location on the map"))
        }

        val updated = current.copy(
            name = cleanName,
            phone = if (current.phone.isNotBlank()) current.phone else cleanPhone,
            email = if (current.phone.isNotBlank()) cleanEmail else current.email,
            address = address.formattedAddress,
            savedAddresses = listOf(address),
            dateOfBirth = dateOfBirth,
            profileSetupComplete = true,
        )
        return try {
            if (FirebaseGate.ready) {
                firestore?.collection("users")?.document(current.id)?.update(
                    mapOf(
                        "name" to updated.name,
                        "phone" to updated.phone,
                        "email" to updated.email,
                        "address" to updated.address,
                        "savedAddresses" to updated.savedAddresses.map { it.toMap() },
                        "dateOfBirth" to updated.dateOfBirth,
                        "profileSetupComplete" to updated.profileSetupComplete,
                    ),
                )?.remote()
            } else {
                store.saveUsers(store.users().filterNot { it.id == current.id } + updated)
                refreshLocalUsers()
            }
            publish(updated)
            Result.success(updated)
        } catch (error: Exception) {
            Result.failure(IllegalStateException(describe(error, "Could not save your profile"), error))
        }
    }

    suspend fun login(
        identifier: String,
        password: String
    ): Result<UserProfile> {
        val id = identifier.trim()

        if (!Validators.isEmail(id) || !Validators.isPassword(password)) {
            return Result.failure(
                IllegalArgumentException(
                    "Enter a valid staff or admin email and password"
                )
            )
        }

        val result = if (FirebaseGate.ready) {
            loginFirebase(id, password)
        } else {
            loginLocal(id, password)
        }

        return result
    }

    fun requestOtp(
        activity: Activity,
        rawPhone: String,
        resend: Boolean
    ) {
        val phone = Validators.normalizePhone(rawPhone)

        if (!Validators.isPhone(phone)) {
            _otpEvents.tryEmit(
                OtpEvent.Failed("Enter a valid 10-digit mobile number")
            )
            return
        }

        val auth = firebaseAuth

        if (auth == null) {
            scope.launch {
                delay(LOCAL_SEND_DELAY_MS)
                otpPhone = phone
                localOtpExpiresAt = clock() + OTP_VALID_MS
                _otpEvents.emit(OtpEvent.CodeSent(phone))
            }
            return
        }

        val callbacks =
            object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                override fun onVerificationCompleted(
                    credential: PhoneAuthCredential
                ) {
                    scope.launch {
                        signInWithPhoneCredential(credential, phone)
                            .onSuccess {
                                _otpEvents.emit(OtpEvent.AutoVerified(it))
                            }
                            .onFailure {
                                _otpEvents.emit(
                                    OtpEvent.Failed(
                                        it.message ?: "Verification failed"
                                    )
                                )
                            }
                    }
                }

                override fun onVerificationFailed(error: FirebaseException) {
                    _otpEvents.tryEmit(
                        OtpEvent.Failed(
                            describe(error, "Could not send the code"),
                            rateLimited = error is FirebaseTooManyRequestsException ||
                                (error is FirebaseAuthException && error.errorCode == "ERROR_QUOTA_EXCEEDED"),
                        )
                    )
                }

                override fun onCodeSent(
                    id: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    verificationId = id
                    resendToken = token
                    otpPhone = phone

                    _otpEvents.tryEmit(OtpEvent.CodeSent(phone))
                }
            }

        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(Validators.toE164(phone))
            .setTimeout(OTP_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        val token = resendToken

        if (resend && token != null && otpPhone == phone) {
            builder.setForceResendingToken(token)
        }

        try {
            PhoneAuthProvider.verifyPhoneNumber(builder.build())
        } catch (error: Exception) {
            _otpEvents.tryEmit(
                OtpEvent.Failed(
                    describe(error, "Could not send the code"),
                    rateLimited = error is FirebaseTooManyRequestsException ||
                        (error is FirebaseAuthException && error.errorCode == "ERROR_QUOTA_EXCEEDED"),
                )
            )
        }
    }

    suspend fun verifyOtp(code: String): Result<PhoneSignIn> {
        val phone = otpPhone
            ?: return Result.failure(
                IllegalStateException("Request a code first")
            )

        val clean = code.trim()

        if (!Validators.isOtp(clean)) {
            return Result.failure(
                IllegalArgumentException("Enter the 6-digit code")
            )
        }

        if (!FirebaseGate.ready) {
            return verifyLocalOtp(phone, clean)
        }

        val id = verificationId
            ?: return Result.failure(
                IllegalStateException(
                    "This code has expired. Request a new one."
                )
            )

        val credential = try {
            PhoneAuthProvider.getCredential(id, clean)
        } catch (error: Exception) {
            return Result.failure(
                IllegalArgumentException(
                    describe(error, "Incorrect code")
                )
            )
        }

        return signInWithPhoneCredential(credential, phone)
    }

    suspend fun completePhoneProfile(
        name: String,
        email: String,
        deliveryAddress: DeliveryAddress,
        dateOfBirth: String,
    ): Result<UserProfile> {
        val cleanName = name.trim()
        val cleanEmail = email.trim().lowercase()

        if (!Validators.isName(cleanName)) {
            return Result.failure(
                IllegalArgumentException("Enter your name")
            )
        }
        if (!Regex("\\d{2}/\\d{2}/\\d{4}").matches(dateOfBirth)) {
            return Result.failure(IllegalArgumentException("Choose your date of birth"))
        }

        val homeAddress = deliveryAddress.copy(
            label = "Home",
            recipientName = cleanName,
            isDefault = true,
        )
        if (homeAddress.city.isBlank() || homeAddress.state.isBlank() || homeAddress.area.isBlank() ||
            !Validators.isAddress(homeAddress.formattedAddress)
        ) {
            return Result.failure(IllegalArgumentException("Enter your city, area, and complete delivery address"))
        }

        if (cleanEmail.isNotEmpty() && !Validators.isEmail(cleanEmail)) {
            return Result.failure(
                IllegalArgumentException(
                    "Enter a valid email or leave it blank"
                )
            )
        }

        val phone = verifiedNewPhone
            ?: return Result.failure(
                IllegalStateException("Verify your phone number again")
            )

        if (!FirebaseGate.ready) {
            val users = store.users()

            if (users.any { it.phone == phone }) {
                return Result.failure(
                    IllegalArgumentException(
                        "An account with this phone already exists"
                    )
                )
            }

            if (cleanEmail.isNotEmpty() &&
                users.any { it.email.equals(cleanEmail, true) }
            ) {
                return Result.failure(
                    IllegalArgumentException(
                        "An account with this email already exists"
                    )
                )
            }

            val user = UserProfile(
                UUID.randomUUID().toString(),
                cleanName,
                cleanEmail,
                phone,
                homeAddress.formattedAddress,
                UserRole.CUSTOMER,
                listOf(homeAddress),
                dateOfBirth = dateOfBirth,
                profileSetupComplete = true,
            )

            store.saveUsers(users + user)
            refreshLocalUsers()
            verifiedNewPhone = null
            publish(user)

            return Result.success(user)
        }

        val uid = firebaseAuth?.currentUser?.uid
            ?: return Result.failure(
                IllegalStateException("Verify your phone number again")
            )

        val profile = UserProfile(
            uid,
            cleanName,
            cleanEmail,
            phone,
            homeAddress.formattedAddress,
            UserRole.CUSTOMER,
            listOf(homeAddress),
            dateOfBirth = dateOfBirth,
            profileSetupComplete = true,
        )

        return try {
            profileEpoch.incrementAndGet()

            firestore
                ?.collection("users")
                ?.document(uid)
                ?.set(profile.toMap())
                ?.remote()

            verifiedNewPhone = null
            publish(profile, profileEpoch.incrementAndGet())

            Result.success(profile)
        } catch (error: Exception) {
            Result.failure(
                IllegalStateException(
                    describe(error, "Could not save your profile")
                )
            )
        }
    }

    fun logout() {
        firebaseAuth?.signOut()
        store.setSession(null)
        clearOtp()
        profileEpoch.incrementAndGet()
        _session.value = Session.SignedOut
    }

    suspend fun updateProfile(
        name: String,
        phone: String,
        address: String
    ): Result<UserProfile> {
        val current = current()
            ?: return Result.failure(
                IllegalArgumentException("Sign in required")
            )

        val cleanName = name.trim()
        val cleanPhone = Validators.normalizePhone(phone)
        val cleanAddress = address.trim()

        if (!Validators.isName(cleanName) || !Validators.isPhone(phone)) {
            return Result.failure(
                IllegalArgumentException(
                    "Enter a name and a valid phone number"
                )
            )
        }

        if (cleanAddress.isNotEmpty() && cleanAddress.length < 8) {
            return Result.failure(
                IllegalArgumentException("Enter a fuller address")
            )
        }

        val updated = current.copy(
            name = cleanName,
            phone = cleanPhone,
            address = cleanAddress
        )

        if (FirebaseGate.ready) {
            try {
                firestore
                    ?.collection("users")
                    ?.document(current.id)
                    ?.update(
                        mapOf(
                            "name" to updated.name,
                            "phone" to updated.phone,
                            "address" to updated.address,
                        ),
                    )
                    ?.remote()
            } catch (error: Exception) {
                return Result.failure(
                    IllegalStateException(
                        describe(error, "Could not save your profile")
                    )
                )
            }
        } else {
            val others = store.users().filter {
                it.id != current.id
            }

            if (others.any { it.phone == cleanPhone }) {
                return Result.failure(
                    IllegalArgumentException(
                        "That phone number is already in use"
                    )
                )
            }

            store.saveUsers(others + updated)
            refreshLocalUsers()
        }

        publish(updated)
        return Result.success(updated)
    }

    suspend fun saveDeliveryAddresses(
        addresses: List<DeliveryAddress>
    ): Result<UserProfile> {
        val current = current()
            ?: return Result.failure(IllegalArgumentException("Sign in required"))
        if (current.role != UserRole.CUSTOMER) {
            return Result.failure(IllegalArgumentException("Only customer accounts can save delivery addresses"))
        }

        val defaultId = addresses.firstOrNull { it.isDefault }?.id ?: addresses.firstOrNull()?.id
        val normalized = addresses.map { it.copy(isDefault = it.id == defaultId) }
        val defaultAddress = normalized.firstOrNull { it.isDefault }
        val updated = current.copy(
            address = defaultAddress?.formattedAddress.orEmpty(),
            savedAddresses = normalized,
        )

        if (FirebaseGate.ready) {
            try {
                firestore
                    ?.collection("users")
                    ?.document(current.id)
                    ?.update(
                        mapOf(
                            "address" to updated.address,
                            "savedAddresses" to normalized.map { it.toMap() },
                        ),
                    )
                    ?.remote()
            } catch (error: Exception) {
                return Result.failure(
                    IllegalStateException(describe(error, "Could not save this delivery address"))
                )
            }
        } else {
            store.saveUsers(store.users().map { if (it.id == current.id) updated else it })
            refreshLocalUsers()
        }

        publish(updated)
        return Result.success(updated)
    }

    suspend fun addStaff(
        name: String,
        identifier: String,
        phone: String,
        password: String
    ): Result<UserProfile> {
        if (current()?.role != UserRole.ADMIN) {
            return Result.failure(
                IllegalArgumentException("Not allowed")
            )
        }

        val cleanId = identifier.trim().lowercase()

        if (FirebaseGate.ready) {
            if (!Validators.isIdentifier(cleanId)) {
                return Result.failure(
                    IllegalArgumentException(
                        "Enter the email or phone the person signed up with"
                    )
                )
            }

            return promote(cleanId, UserRole.STAFF)
        }

        if (!Validators.isEmail(cleanId)) {
            return Result.failure(
                IllegalArgumentException("Enter a valid email")
            )
        }

        val cleanName = name.trim()
        val cleanPhone = Validators.normalizePhone(phone)

        if (!Validators.isName(cleanName) ||
            !Validators.isPhone(phone) ||
            !Validators.isPassword(password)
        ) {
            return Result.failure(
                IllegalArgumentException(
                    "Name, phone, and a 6-character password are required"
                )
            )
        }

        val users = store.users()

        if (users.any { it.email.equals(cleanId, true) }) {
            return Result.failure(
                IllegalArgumentException(
                    "An account with this email already exists"
                )
            )
        }

        if (users.any { it.phone == cleanPhone }) {
            return Result.failure(
                IllegalArgumentException(
                    "An account with this phone already exists"
                )
            )
        }

        val user = UserProfile(
            UUID.randomUUID().toString(),
            cleanName,
            cleanId,
            cleanPhone,
            "",
            UserRole.STAFF
        )

        store.saveUsers(users + user)
        store.savePassword(cleanId, Passwords.hash(password))
        refreshLocalUsers()

        return Result.success(user)
    }

    suspend fun setRole(
        userId: String,
        role: UserRole
    ): Result<Unit> {
        if (current()?.role != UserRole.ADMIN) {
            return Result.failure(
                IllegalArgumentException("Not allowed")
            )
        }

        if (userId == current()?.id) {
            return Result.failure(
                IllegalArgumentException(
                    "You can't change your own role here"
                )
            )
        }

        if (FirebaseGate.ready) {
            return try {
                firestore
                    ?.collection("users")
                    ?.document(userId)
                    ?.update("role", role.name)
                    ?.remote()

                _users.value = _users.value.map {
                    if (it.id == userId) it.copy(role = role) else it
                }

                Result.success(Unit)
            } catch (error: Exception) {
                Result.failure(
                    IllegalStateException(
                        describe(error, "Could not update that account")
                    )
                )
            }
        }

        val users = store.users()

        if (users.none { it.id == userId }) {
            return Result.failure(
                IllegalArgumentException("Account not found")
            )
        }

        store.saveUsers(
            users.map {
                if (it.id == userId) it.copy(role = role) else it
            }
        )

        refreshLocalUsers()
        return Result.success(Unit)
    }

    suspend fun assignStaffBranch(userId: String, branchId: String): Result<Unit> {
        if (current()?.role != UserRole.ADMIN) return Result.failure(IllegalArgumentException("Admin access required"))
        if (branchId.isBlank()) return Result.failure(IllegalArgumentException("Choose a branch"))
        return try {
            if (FirebaseGate.ready) {
                firestore?.collection("users")?.document(userId)?.update("branchId", branchId)?.remote()
                _users.value = _users.value.map { if (it.id == userId) it.copy(branchId = branchId) else it }
            } else {
                val users = store.users()
                if (users.none { it.id == userId }) return Result.failure(IllegalArgumentException("Account not found"))
                store.saveUsers(users.map { if (it.id == userId) it.copy(branchId = branchId) else it })
                refreshLocalUsers()
            }
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(IllegalStateException(describe(error, "Could not assign this staff member")))
        }
    }

    private fun verifyLocalOtp(
        phone: String,
        code: String
    ): Result<PhoneSignIn> {
        if (localOtpExpiresAt == 0L || clock() > localOtpExpiresAt) {
            return Result.failure(
                IllegalArgumentException(
                    "This code has expired. Request a new one."
                )
            )
        }

        if (code != DemoAccounts.DEMO_OTP) {
            return Result.failure(
                IllegalArgumentException(
                    "Incorrect code. Use the development OTP 123456."
                )
            )
        }

        clearOtp()

        val user = store.users().find {
            it.phone == phone
        }

        if (user == null) {
            verifiedNewPhone = phone
            return Result.success(PhoneSignIn.NewUser(phone))
        }

        publish(user)
        return Result.success(PhoneSignIn.Existing(user))
    }

    private suspend fun signInWithPhoneCredential(
        credential: PhoneAuthCredential,
        phone: String
    ): Result<PhoneSignIn> {
        val auth = firebaseAuth
            ?: return Result.failure(
                IllegalStateException("Phone sign-in is unavailable")
            )

        return try {
            profileEpoch.incrementAndGet()

            val signedIn = auth
                .signInWithCredential(credential)
                .remote()

            val uid = signedIn.user?.uid
                ?: return Result.failure(
                    IllegalStateException("Verification failed")
                )

            clearOtp()

            val resolved = signInFromVerifiedUid(uid, phone)

            resolved.onSuccess { signIn ->
                if (signIn is PhoneSignIn.Existing) {
                    publish(
                        signIn.user,
                        profileEpoch.incrementAndGet()
                    )
                }
            }.onFailure {
                if (auth.currentUser != null) {
                    auth.signOut()
                }
            }

            resolved
        } catch (error: Exception) {
            if (auth.currentUser != null) {
                auth.signOut()
            }

            Result.failure(
                IllegalArgumentException(
                    describe(error, "Verification failed")
                )
            )
        }
    }

    /**
     * Checks the profile for the authenticated Firebase UID.
     * If no profile exists, the verified phone can continue
     * through the customer registration flow.
     *
     * Phone-number lookup is intentionally skipped here because
     * the existing Firestore rules do not permit that query.
     */
    private suspend fun signInFromVerifiedUid(
        uid: String,
        phone: String
    ): Result<PhoneSignIn> {
        return try {
            val snapshot = firestore
                ?.collection("users")
                ?.document(uid)
                ?.get()
                ?.remote()

            val byUid = snapshot?.toUserOrNull()

            if (snapshot?.exists() == true && byUid == null) {
                return Result.failure(
                    IllegalStateException(
                        "Your account profile is incomplete or has an invalid role. Contact support."
                    )
                )
            }

            if (byUid != null) {
                return Result.success(
                    PhoneSignIn.Existing(byUid)
                )
            }

            verifiedNewPhone = phone

            Result.success(
                PhoneSignIn.NewUser(phone)
            )
        } catch (error: Exception) {
            Result.failure(
                IllegalStateException(
                    describe(error, "Could not verify your account")
                )
            )
        }
    }

    private fun clearOtp() {
        verificationId = null
        resendToken = null
        otpPhone = null
        localOtpExpiresAt = 0L
    }

    private fun loginLocal(
        identifier: String,
        password: String
    ): Result<UserProfile> {
        val phone = Validators.normalizePhone(identifier)
        val email = identifier.trim().lowercase()

        val user = store.users().find { profile ->
            profile.email.equals(email, true) ||
                    (phone.length == 10 && profile.phone == phone)
        } ?: return Result.failure(
            IllegalArgumentException(
                "Incorrect email/phone or password"
            )
        )

        if (user.role == UserRole.CUSTOMER) {
            return Result.failure(
                IllegalArgumentException(
                    "Customers must sign in with their mobile number and OTP"
                )
            )
        }

        val hash = store.passwordHash(user.email)

        if (hash == null || hash != Passwords.hash(password)) {
            return Result.failure(
                IllegalArgumentException(
                    "Incorrect email or password"
                )
            )
        }

        publish(user)
        return Result.success(user)
    }

    private suspend fun loginFirebase(
        identifier: String,
        password: String
    ): Result<UserProfile> {
        if (!Validators.isEmail(identifier)) {
            return Result.failure(
                IllegalArgumentException(
                    "Use \"Continue with phone OTP\" to sign in with a phone number"
                )
            )
        }

        val email = identifier.trim().lowercase()

        return try {
            val result = firebaseAuth
                ?.signInWithEmailAndPassword(email, password)
                ?.remote()

            val uid = result?.user?.uid
                ?: return Result.failure(
                    IllegalArgumentException("Sign in failed")
                )

            val profile = try {
                fetchOrCreate(uid, email)
            } catch (error: Exception) {
                firebaseAuth?.signOut()

                return Result.failure(
                    IllegalStateException(
                        describe(error, "Could not load your profile")
                    )
                )
            }

            if (profile.role == UserRole.CUSTOMER && result.user?.isEmailVerified != true) {
                val sent = runCatching { result.user?.sendEmailVerification()?.remote() }.isSuccess
                firebaseAuth?.signOut()
                val message = if (sent) {
                    "Verify your email first. We sent a verification link; check your inbox and spam folder, then sign in again."
                } else {
                    "Verify your email before signing in. Open the verification email we sent when you created your account."
                }
                return Result.failure(IllegalArgumentException(message))
            }

            publish(profile)
            Result.success(profile)
        } catch (_: FirebaseAuthInvalidUserException) {
            Result.failure(
                IllegalArgumentException(
                    "No account found for that email"
                )
            )
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            Result.failure(
                IllegalArgumentException(
                    "Incorrect email or password"
                )
            )
        } catch (error: Exception) {
            Result.failure(
                IllegalArgumentException(
                    describe(error, "Sign in failed")
                )
            )
        }
    }

    private suspend fun promote(
        identifier: String,
        role: UserRole
    ): Result<UserProfile> {
        val field = if (Validators.isEmail(identifier)) {
            "email"
        } else {
            "phone"
        }

        val value = if (field == "email") {
            identifier
        } else {
            Validators.normalizePhone(identifier)
        }

        val snap = try {
            firestore
                ?.collection("users")
                ?.whereEqualTo(field, value)
                ?.limit(1)
                ?.get()
                ?.remote()
        } catch (error: Exception) {
            return Result.failure(
                IllegalStateException(
                    describe(error, "Could not find that account")
                )
            )
        }

        val doc = snap?.documents?.firstOrNull()
            ?: return Result.failure(
                IllegalArgumentException(
                    "No account uses that $field yet. Ask them to sign up first."
                )
            )

        if (doc.id == current()?.id) {
            return Result.failure(
                IllegalArgumentException(
                    "You can't change your own role here"
                )
            )
        }

        return try {
            firestore
                ?.collection("users")
                ?.document(doc.id)
                ?.update("role", role.name)
                ?.remote()

            val user = doc.toUserOrNull()?.copy(role = role)
                ?: return Result.failure(
                    IllegalStateException(
                        "Could not read that account"
                    )
                )

            _users.value = (
                    _users.value.filter { it.id != user.id } + user
                    )

            Result.success(user)
        } catch (error: Exception) {
            Result.failure(
                IllegalStateException(
                    describe(error, "Could not update that account")
                )
            )
        }
    }

    private suspend fun loadRemoteProfile(uid: String) {
        val epoch = profileEpoch.get()

        val existing = try {
            firestore
                ?.collection("users")
                ?.document(uid)
                ?.get()
                ?.remote()
                ?.toUserOrNull()
        } catch (_: Exception) {
            null
        }

        if (epoch != profileEpoch.get()) return

        if (existing == null) {
            if (_session.value is Session.Loading) {
                _session.value = Session.SignedOut
            }
            return
        }

        publish(existing, epoch)
    }

    private suspend fun fetchOrCreate(
        uid: String,
        email: String
    ): UserProfile {
        val existing = firestore
            ?.collection("users")
            ?.document(uid)
            ?.get()
            ?.remote()
            ?.toUserOrNull()

        if (existing != null) return existing

        val created = UserProfile(
            id = uid,
            name = email.substringBefore("@")
                .replaceFirstChar { it.uppercase() },
            email = email,
            phone = "",
            address = "",
            role = UserRole.CUSTOMER
        )

        firestore
            ?.collection("users")
            ?.document(uid)
            ?.set(created.toMap())
            ?.remote()

        return created
    }

    private fun publish(
        profile: UserProfile,
        epoch: Int = profileEpoch.incrementAndGet()
    ) {
        if (epoch < profileEpoch.get()) return

        _session.value = Session.Ready(profile)

        if (!FirebaseGate.ready) {
            store.setSession(profile.id)
        }
    }

    private fun refreshLocalUsers() {
        _users.value = store.users()
    }

    private fun describe(
        error: Throwable,
        fallback: String
    ): String = when {
        error is FirebaseNetworkException -> NO_NETWORK

        error is TimeoutCancellationException ->
            "The server did not respond. Check your connection and try again."

        error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
            NO_NETWORK

        error is FirebaseTooManyRequestsException ->
            "Too many attempts. Please wait a while and try again."

        error is FirebaseAuthInvalidCredentialsException ->
            when (error.errorCode) {
                "ERROR_INVALID_VERIFICATION_CODE" ->
                    "Incorrect code. Check the SMS and try again."

                "ERROR_SESSION_EXPIRED" ->
                    "This code has expired. Request a new one."

                "ERROR_INVALID_PHONE_NUMBER" ->
                    "That phone number is not valid."

                else -> error.message ?: fallback
            }

        error is FirebaseAuthException &&
                error.message.orEmpty().contains("region", ignoreCase = true) ->
            SMS_REGION_BLOCKED

        error is FirebaseAuthException &&
                (error.errorCode == "ERROR_MISSING_CLIENT_IDENTIFIER" ||
                    error.message.orEmpty().contains("missing a valid app identifier", ignoreCase = true)) ->
            "Firebase app verification is not configured. Check the app's package ID and register this build's SHA-1 and SHA-256 fingerprints in Firebase Console."

        error is FirebaseAuthException &&
                error.message.orEmpty().contains("certificate hash", ignoreCase = true) ->
            "Firebase could not verify this app. Add this app's SHA-1 and SHA-256 signing fingerprints in Firebase project settings."

        error is FirebaseAuthException &&
                error.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
            "Phone sign-in is not enabled in Firebase Authentication. Enable the Phone provider and allowed SMS regions."

        error is FirebaseAuthException &&
                error.errorCode == "ERROR_QUOTA_EXCEEDED" ->
            "We have sent too many codes for now. Please try again later."

        else -> error.message ?: fallback
    }

    companion object {
        const val OTP_TIMEOUT_SECONDS = 60L
        const val OTP_VALID_MS = 5 * 60 * 1000L
        const val LOCAL_SEND_DELAY_MS = 600L

        private const val NO_NETWORK =
            "No internet connection. Check your network and try again."

        private const val SMS_REGION_BLOCKED =
            "Firebase is not allowing SMS to this country yet. Enable India in Authentication → Settings → SMS region policy. For development, add a test phone number under Authentication → Sign-in method → Phone (Phone numbers for testing) instead of waiting for real SMS."
    }
}
