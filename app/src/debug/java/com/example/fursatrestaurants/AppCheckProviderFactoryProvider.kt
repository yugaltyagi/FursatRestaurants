package com.example.fursatrestaurants

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

object AppCheckProviderFactoryProvider {
    fun create(): AppCheckProviderFactory = DebugAppCheckProviderFactory.getInstance()
}
