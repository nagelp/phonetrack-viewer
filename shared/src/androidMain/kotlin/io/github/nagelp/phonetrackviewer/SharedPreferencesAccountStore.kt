package io.github.nagelp.phonetrackviewer

import android.content.Context
import io.github.nagelp.phonetrackviewer.api.Account

/**
 * Stores the login in the app's private SharedPreferences file, which other apps can't
 * read. Backups are turned off in the app's manifest, so the app password doesn't leave
 * the phone either.
 */
class SharedPreferencesAccountStore(context: Context) : AccountStore {
    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    override fun load(): Account? = Account(
        serverUrl = prefs.getString(SERVER, null) ?: return null,
        loginName = prefs.getString(LOGIN, null) ?: return null,
        appPassword = prefs.getString(PASSWORD, null) ?: return null,
    )

    override fun save(account: Account) {
        prefs.edit()
            .putString(SERVER, account.serverUrl)
            .putString(LOGIN, account.loginName)
            .putString(PASSWORD, account.appPassword)
            .apply() // writes to disk in the background
    }

    override fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val SERVER = "server_url"
        const val LOGIN = "login_name"
        const val PASSWORD = "app_password"
    }
}
