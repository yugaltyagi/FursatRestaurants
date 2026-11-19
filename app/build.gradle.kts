import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Keep Maps credentials in the ignored root maps-secrets.properties file.
val mapsSecrets = Properties().apply {
    rootProject.file("maps-secrets.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val mapsApiKey = mapsSecrets.getProperty("MAPS_API_KEY", "").trim()

// -PfursatLocal builds without Firebase so the app runs on its on-device sample data.
if (file("google-services.json").exists() && !project.hasProperty("fursatLocal")) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.example.fursatrestaurants"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.fursatrestaurants"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        animationsDisabled = true
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.navigation.ui.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.messaging)
    implementation(libs.coil)
    implementation(libs.play.services.maps)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestUtil(libs.androidx.test.orchestrator)
}
