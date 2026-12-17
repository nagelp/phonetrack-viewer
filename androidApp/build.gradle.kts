// The Android app: just MainActivity, the manifest and resources. All real code is in
// :shared. AGP 9 compiles Kotlin itself ("built-in Kotlin"), so no Kotlin plugin is
// needed here apart from the Compose compiler plugin.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.nagelp.phonetrackviewer"
    compileSdk {
        // Compose 1.13 needs API 37.1 or newer to compile against (a "minor" API level).
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // The permanent identity of the app on devices and in app stores. Can't be
        // changed after the first public release.
        applicationId = "io.github.nagelp.phonetrackviewer"
        minSdk = 26 // Android 8.0
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            // R8 removes unused code and shrinks the APK considerably.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    // F-Droid wants reproducible APKs without Google's encrypted dependency metadata block.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}
