package io.github.nagelp.phonetrackviewer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.nagelp.phonetrackviewer.ui.App

/**
 * The app's only Activity: Android's entry point for a screen. It just hands over to the
 * Compose UI in :shared. Android may destroy and recreate it at any time (rotation,
 * memory pressure); the state that must survive lives in AppViewModel.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the status and navigation bars, as current Android guidelines want.
        // Compose's Scaffold then keeps the content clear of them.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val accountStore = SharedPreferencesAccountStore(applicationContext)
        val localNetwork = AndroidLocalNetwork(applicationContext)
        val settings = SharedPreferencesSettings(applicationContext)
        setContent { App(accountStore, localNetwork, settings) }
    }
}
