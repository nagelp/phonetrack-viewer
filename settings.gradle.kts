rootProject.name = "phonetrack-viewer"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

// shared:     all app logic and UI, in Kotlin Multiplatform form (Android only for now,
//             an iOS target can be added here later).
// androidApp: the thin Android application around it (MainActivity, manifest, icon).
include(":shared", ":androidApp")
