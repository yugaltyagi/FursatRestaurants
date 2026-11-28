package com.example.fursatrestaurants

import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

object AppCheckProviderFactoryProvider {
    fun create(): AppCheckProviderFactory = PlayIntegrityAppCheckProviderFactory.getInstance()
}
