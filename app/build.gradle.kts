plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.thomasgleiforst.androidgame"
    compileSdk = 36

    defaultConfig {
        // The Google Play app. Debug builds keep the old ID (see androidComponents below).
        applicationId = "com.gleiforst.gamelab"
        minSdk = 26
        // Google Play needs new apps and updates to target API 36 (Android 16) from Aug 31, 2026.
        targetSdk = 36
        // Play needs a higher versionCode for every upload, so CI passes its run number.
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.$versionCode"
    }

    signingConfigs {
        // A fixed debug key checked into the repo, so every CI build is signed the same way
        // and a new APK installs over the old one instead of needing an uninstall.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The Google Play upload key. It is never committed: CI decodes it from the
        // RELEASE_KEYSTORE_BASE64 secret and passes its path and password in these variables.
        val releaseStore = System.getenv("RELEASE_KEYSTORE_FILE")
        if (!releaseStore.isNullOrEmpty()) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "upload"
                keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            resValue("string", "app_name", "Game Lab")
        }
        release {
            resValue("string", "app_name", "Game Labs")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Unsigned when the upload key isn't available (local builds, forks).
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        // BuildConfig.DEBUG shows the dev tools in debug builds (every CI build) only.
        buildConfig = true
    }
}

// Test builds (the debug APK from GitHub releases) keep their old ID, so installs on phones
// keep updating with their scores, and they sit next to the Play Store app instead of clashing.
androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        variant.applicationId.set("com.thomasgleiforst.androidgame")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.play.games)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
}
