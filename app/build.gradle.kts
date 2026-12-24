import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.kapt)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.androidx.navigation.safeargs)
    alias(libs.plugins.play.publisher)
}

// ── Signing config (create keystore.properties to enable release signing) ──
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

// ── Firebase config (create firebase.properties to enable cloud sync) ──
val firebasePropertiesFile = rootProject.file("firebase.properties")
val firebaseProperties = Properties()
if (firebasePropertiesFile.exists()) {
    firebaseProperties.load(FileInputStream(firebasePropertiesFile))
}

// ── Routes API config (create routes.properties when live domain is ready) ──
val routesPropertiesFile = rootProject.file("routes.properties")
val routesProperties = Properties()
if (routesPropertiesFile.exists()) {
    routesProperties.load(FileInputStream(routesPropertiesFile))
}

android {
    namespace = "com.geardex.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.geardex.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 34
        versionName = "1.6.19"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Support all common ABIs for Play Store
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }

        // Firebase build config fields (populated from firebase.properties)
        buildConfigField("boolean", "FIREBASE_ENABLED",
            firebaseProperties.getProperty("firebase.enabled", "false"))
        buildConfigField("String", "FIREBASE_APP_ID",
            "\"${firebaseProperties.getProperty("firebase.appId", "")}\"")
        buildConfigField("String", "FIREBASE_API_KEY",
            "\"${firebaseProperties.getProperty("firebase.apiKey", "")}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID",
            "\"${firebaseProperties.getProperty("firebase.projectId", "")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID",
            "\"${firebaseProperties.getProperty("google.webClientId", "")}\"")
        buildConfigField("String", "ROUTES_API_BASE_URL",
            "\"${routesProperties.getProperty("routes.apiBaseUrl", "").trimEnd('/')}\"")
        buildConfigField("String", "ROUTES_WEB_HOST",
            "\"${routesProperties.getProperty("routes.webHost", "routes.geardex.app")}\"")
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_UPDATE_CHECK", "true")
            buildConfigField("String", "GITHUB_REPO", "\"TheoSfak/GearDex\"")
        }
        create("playstore") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_UPDATE_CHECK", "false")
            buildConfigField("String", "GITHUB_REPO", "\"\"")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            val debugRoutesUrl = routesProperties.getProperty("routes.debugApiBaseUrl", "http://10.0.2.2:8080").trimEnd('/')
            buildConfigField("String", "ROUTES_API_BASE_URL", "\"$debugRoutesUrl\"")
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    bundle {
        language {
            // Keep supported app languages available in generated artifacts
            enableSplit = true
        }
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
    }

    androidResources {
        // Only bundle supported app localizations
        localeFilters += listOf("en", "el", "de", "fr", "it", "es")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = true
        // Treat missing translations as error
        error += "MissingTranslation"
        // These noisy advisory checks are tracked separately from release-blocking lint.
        disable += listOf(
            "AndroidGradlePluginVersion",
            "GradleDependency",
            "KaptUsageInsteadOfKsp",
            "Overdraw",
            "SetTextI18n",
            "UnusedResources",
            "UseCompoundDrawables",
            "UselessParent",
            "VectorPath"
        )
    }

    // The github flavour ships outside Play; never let it be published there.
    playConfigs {
        register("github") {
            enabled.set(false)
        }
    }

    // Room schema export directory for AutoMigration
    defaultConfig {
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }
}

// ── Play publishing (Gradle Play Publisher) ───────────────────────────
// Uploads the signed bundle to Play, taking release notes from
// src/playstore/play/release-notes/<locale>/production.txt. The one-time
// Google Cloud and Play Console setup is in play-store/play-publishing-setup.md.
//
// The credentials file is gitignored. Without it the publish tasks fail at
// execution time; configuring and building the project is unaffected.
play {
    val credentials = rootProject.file("play-service-account.json")
    if (credentials.exists()) {
        serviceAccountCredentials.set(credentials)
    }
    defaultToAppBundles.set(true)
    track.set("production")
    // Upload as a draft only. Nothing goes to Google for review until someone
    // presses the button in Play Console.
    releaseStatus.set(com.github.triplet.gradle.androidpublisher.ReleaseStatus.DRAFT)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.fragment.ktx)

    // Navigation
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.navigation.ui)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    kapt(libs.androidx.room.compiler)

    // Lifecycle
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.livedata)
    implementation(libs.androidx.lifecycle.runtime)

    // Hilt
    implementation(libs.hilt.android)
    kapt(libs.hilt.compiler)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // WorkManager
    implementation(libs.work.runtime)

    // Hilt WorkManager integration
    implementation(libs.hilt.work)
    kapt(libs.hilt.work.compiler)

    // Firebase (no google-services.json needed — uses manual init via firebase.properties)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // Vico charts
    implementation(libs.vico.views)

    // ML Kit Text Recognition (bundled — no Play Services needed, works offline)
    implementation(libs.mlkit.text.recognition)

    // Glance App Widget
    implementation(libs.glance.appwidget)

    // Google Sign-In
    implementation(libs.play.services.auth)

    // Play Services base, pinned ahead of the version Firebase and ML Kit request:
    // older releases call the Window.setStatusBarColor/setNavigationBarColor APIs that
    // Android 15 deprecated, which Play Console flags against the release.
    implementation(libs.play.services.base)

    // Routes (OSM map, HTTP client, Fused Location)
    implementation(libs.osmdroid)
    implementation(libs.okhttp)
    implementation(libs.play.services.location)
}
