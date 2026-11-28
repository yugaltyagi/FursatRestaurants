package com.example.fursatrestaurants

import android.app.Application
import android.content.Context
import com.example.fursatrestaurants.data.local.LocalStore
import com.example.fursatrestaurants.data.repo.AuthRepository
import com.example.fursatrestaurants.data.repo.BranchRepository
import com.example.fursatrestaurants.data.repo.CartRepository
import com.example.fursatrestaurants.data.repo.FirebaseGate
import com.example.fursatrestaurants.data.repo.ImageStore
import com.example.fursatrestaurants.data.repo.MenuRepository
import com.example.fursatrestaurants.data.repo.OrderRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class FursatApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        FirebaseGate.install(this)
        if (FirebaseGate.ready) {
            FirebaseAppCheck.getInstance(FirebaseApp.getInstance()).installAppCheckProviderFactory(
                AppCheckProviderFactoryProvider.create(),
            )
        }
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.20).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("food_image_cache")).maxSizePercent(0.04).build() }
        .crossfade(120)
        .build()
}

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val store = LocalStore(context)
    val images = ImageStore(context)
    val auth = AuthRepository(store, scope)
    val menu = MenuRepository(store, auth, scope)
    val branches = BranchRepository(auth, scope)
    val cart = CartRepository(store, menu, auth, scope)
    val orders = OrderRepository(store, auth, cart, menu, branches, scope)
}
