package io.github.nagelp.phonetrackviewer

import io.github.nagelp.phonetrackviewer.api.Account

/** Keeps the login between app starts. The Android version is SharedPreferencesAccountStore. */
interface AccountStore {
    fun load(): Account?
    fun save(account: Account)
    fun clear()
}
