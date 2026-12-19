import java.util.Properties

/**
 * Build configuration for the `:app` Android application module.
 *
 * Configures Jetpack Compose UI, Java 17 / Kotlin compilation, Room persistence via KSP,
 * backend API base URL via gitignored `local.properties`, and test dependencies.
 */
plugins {
    // Android application plugin for building APKs/AABs
    alias(libs.plugins.android.application)
    // Kotlin support for Android
    alias(libs.plugins.kotlin.android)
    // Compose compiler Gradle plugin (required for Kotlin 2.0+ Compose projects)
    alias(libs.plugins.kotlin.compose)
    // Kotlinx Serialization for backend API JSON contracts
    alias(libs.plugins.kotlin.serialization)
    // Kotlin Symbol Processing (KSP) for compile-time code generation (e.g., Room)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val backendBaseUrl = (
    localProps.getProperty("backend.baseUrl")
        ?: System.getenv("BACKEND_BASE_URL")
        ?: ""
).trim()

val releaseStoreFilePath = (
    localProps.getProperty("release.storeFile")
        ?: System.getenv("RELEASE_STORE_FILE")
        ?: ""
).trim()
val releaseStorePassword = (
    localProps.getProperty("release.storePassword")
        ?: System.getenv("RELEASE_STORE_PASSWORD")
        ?: ""
).trim()
val releaseKeyAlias = (
    localProps.getProperty("release.keyAlias")
        ?: System.getenv("RELEASE_KEY_ALIAS")
        ?: ""
).trim()
val releaseKeyPassword = (
    localProps.getProperty("release.keyPassword")
        ?: System.getenv("RELEASE_KEY_PASSWORD")
        ?: ""
).trim()
val hasReleaseSigning = releaseStoreFilePath.isNotEmpty() &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty() &&
    file(releaseStoreFilePath).exists()

android {
    // Package namespace used for generated R and BuildConfig classes
    namespace = "com.one.app"
    // Android SDK API level used to compile the app
    compileSdk = 35

    defaultConfig {
        applicationId = "com.one.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // Runner used for androidTest instrumentation suites
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "BACKEND_BASE_URL", "\"$backendBaseUrl\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFilePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // Align Java and Kotlin bytecode targets to JVM 17
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        // Enable Jetpack Compose UI toolkit
        compose = true
        buildConfig = true
    }

    sourceSets {
        // Expose exported Room schemas to androidTest for MigrationTestHelper
        getByName("androidTest").assets.srcDirs("$projectDir/schemas")
    }
}

ksp {
    // Export Room database schemas to track schema history and verify migrations
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // AndroidX Core & Lifecycle (including Compose lifecycle and ViewModel integration)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Jetpack Compose UI & Material 3 (versions aligned via Compose BOM)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    // Navigation for Jetpack Compose
    implementation(libs.androidx.navigation.compose)

    // Room local SQLite persistence with Kotlin coroutines support and KSP compiler
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // WorkManager for session finalization/recovery and Google Play Services Location
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.services.location)
    // OpenStreetMap map rendering (free, no API key required)
    implementation(libs.osmdroid.android)
    // HTTP client and JSON serialization for backend API auth & PostgreSQL sync
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)

    // Local JVM unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // On-device/emulator instrumented tests (Compose UI, Room migrations, coroutines)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.ui.test.junit4)

    // Debug-only Compose inspection tooling and test activity manifest
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
