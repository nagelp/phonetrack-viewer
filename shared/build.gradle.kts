// The shared module: everything except the Android entry point.
//
// Kotlin Multiplatform splits code into "source sets":
//   src/commonMain   plain Kotlin + Compose, no Android APIs. Most code lives here so an
//                    iOS app can reuse it later.
//   src/androidMain  the few Android-specific pieces (storage, dynamic colour, back button).
// `expect` declarations in commonMain are filled in by `actual` ones in androidMain.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    android {
        namespace = "io.github.nagelp.phonetrackviewer.shared"
        compileSdk {
            // Compose 1.13 needs API 37.1 or newer to compile against (a "minor" API level).
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 26
        // Run the tests in src/commonTest on the PC's JVM: ./gradlew :shared:testAndroidHostTest
        withHostTest {}
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.maplibre.compose)
        }
        androidMain.dependencies {
            // OkHttp does the actual HTTP work on Android; Ktor picks it up automatically.
            implementation(libs.ktor.client.okhttp)
            implementation(libs.androidx.activity.compose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
