import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Keep Maps credentials in the ignored root maps-secrets.properties file.
val mapsSecrets = Properties().apply {
    rootProject.file("maps-secrets.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val mapsApiKey = mapsSecrets.getProperty("MAPS_API_KEY", "").trim()
val releaseSigningFile = rootProject.file("release-signing.properties")
val releaseSigning = Properties().apply {
    releaseSigningFile.takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val releaseStorePath = releaseSigning.getProperty("storeFile", "").trim()
val fursatApplicationId = "com.example.fursatrestaurants"
val releaseSigningConfigured = releaseStorePath.isNotBlank()
    && releaseSigning.getProperty("storePassword", "").isNotBlank()
    && releaseSigning.getProperty("keyAlias", "").isNotBlank()
    && releaseSigning.getProperty("keyPassword", "").isNotBlank()
    && rootProject.file(releaseStorePath).isFile

val releasePackagingRequested = gradle.startParameter.taskNames.any {
    it.substringAfterLast(':') in setOf("assembleRelease", "bundleRelease")
}

// Check release-only configuration while configuring release packaging. This
// leaves sample/debug builds untouched and avoids a custom validation task.
if (releasePackagingRequested) {
    if (fursatApplicationId.startsWith("com.example.")) {
        throw GradleException("Choose the permanent Play Store application ID before creating a release bundle.")
    }
    if (!file("google-services.json").isFile) {
        throw GradleException("Release builds require app/google-services.json; local sample mode must not ship.")
    }
    if (mapsApiKey.isBlank()) {
        throw GradleException("Release builds require MAPS_API_KEY in the ignored root maps-secrets.properties file.")
    }
    if (!releaseSigningConfigured) {
        throw GradleException("Release builds require a valid ignored root release-signing.properties and keystore.")
    }
}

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
        applicationId = fursatApplicationId
        minSdk = 24
        targetSdk = 37
        versionCode = 2
        versionName = "1.2.3"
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
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.create("configuredRelease") {
                    storeFile = rootProject.file(releaseStorePath)
                    storePassword = releaseSigning.getProperty("storePassword")
                    keyAlias = releaseSigning.getProperty("keyAlias")
                    keyPassword = releaseSigning.getProperty("keyPassword")
                }
            }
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

androidComponents {
    onVariants(selector().all()) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("Fursat-${variant.name}.apk")
        }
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
    implementation(libs.firebase.functions)
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)
    implementation("com.cashfree.pg:api:2.6.1")
    implementation(libs.coil)
    implementation(libs.play.services.maps)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestUtil(libs.androidx.test.orchestrator)
}
