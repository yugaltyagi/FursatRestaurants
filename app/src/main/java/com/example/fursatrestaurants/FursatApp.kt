package com.example.fursatrestaurants

import android.app.Application
import android.content.Context
import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.repo.AuthRepository
import com.example.fursatrestaurants.data.repo.CartRepository
import com.example.fursatrestaurants.data.repo.FirebaseGate
import com.example.fursatrestaurants.data.repo.ImageStore
import com.example.fursatrestaurants.data.repo.MenuRepository
import com.example.fursatrestaurants.data.repo.OrderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class FursatApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        FirebaseGate.install(this)
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = LocalStore(context)
    val images = ImageStore(context)
    val auth = AuthRepository(store, scope)
    val menu = MenuRepository(store, auth, scope)
    val cart = CartRepository(store, menu, auth, scope)
    val orders = OrderRepository(store, auth, cart, scope)
}
