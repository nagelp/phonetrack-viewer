package io.github.nagelp.phonetrackviewer.api

import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.delete
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Nextcloud Login Flow v2, see
 * https://docs.nextcloud.com/server/latest/developer_manual/client_apis/LoginFlow/index.html
 *
 * 1. [start] asks the server for a login URL and a secret poll token.
 * 2. The user opens the login URL in the browser, logs in (with 2FA, SSO, whatever the
 *    server uses) and grants access. The app never sees the real password.
 * 3. [awaitAccount] polls the server until it hands out an app password.
 */
class LoginFlow(private val http: HttpClient, private val serverUrl: String) {

    class Started(val loginUrl: String, internal val pollEndpoint: String, internal val pollToken: String)

    suspend fun start(): Started {
        val text = http.post("$serverUrl/index.php/login/v2").bodyAsText()
        val json = try {
            Json.parseToJsonElement(text)
        } catch (e: IllegalArgumentException) {
            throw NotNextcloudException()
        }
        val poll = (json as? JsonObject)?.get("poll") ?: throw NotNextcloudException()
        val loginUrl = json.stringAt("login") ?: throw NotNextcloudException()
        // We will hand this URL to the browser, so make sure it is a web address.
        if (!loginUrl.startsWith("https://") && !loginUrl.startsWith("http://")) throw NotNextcloudException()
        return Started(
            loginUrl = loginUrl,
            pollEndpoint = poll.stringAt("endpoint") ?: throw NotNextcloudException(),
            pollToken = poll.stringAt("token") ?: throw NotNextcloudException(),
        )
    }

    /** Waits until the user has granted access in the browser. Cancel the coroutine to give up. */
    suspend fun awaitAccount(started: Started): Account {
        // The poll token is valid for 20 minutes.
        return withTimeoutOrNull(20.minutes) {
            var account: Account? = null
            while (account == null) {
                delay(2.seconds)
                account = poll(started)
            }
            account
        } ?: throw LoginTimeoutException()
    }

    /** Asks once; null means the user hasn't finished yet. */
    private suspend fun poll(started: Started): Account? {
        val response = http.submitForm(
            url = started.pollEndpoint,
            formParameters = parameters { append("token", started.pollToken) },
        ) {
            expectSuccess = false // 404 just means "not yet"
        }
        if (response.status != HttpStatusCode.OK) return null
        val json = Json.parseToJsonElement(response.bodyAsText())
        return Account(
            // The URL the user entered has just worked, so keep using it.
            serverUrl = serverUrl,
            loginName = json.stringAt("loginName") ?: throw NotNextcloudException(),
            appPassword = json.stringAt("appPassword") ?: throw NotNextcloudException(),
        )
    }
}

/** Deletes the app password on the server, so it can't be used any more. */
suspend fun revokeAppPassword(http: HttpClient, account: Account) {
    http.delete("${account.serverUrl}/ocs/v2.php/core/apppassword") { authenticate(account) }
}

class NotNextcloudException : Exception("This address doesn't answer like a Nextcloud server.")

class LoginTimeoutException : Exception("The login took too long. Please try again.")

/**
 * Turns what the user typed into a base URL: `cloud.example.org/` becomes
 * `https://cloud.example.org`. An explicit `http://` is kept (Android will still refuse
 * unencrypted connections).
 */
fun normalizeServerUrl(input: String): String {
    var url = input.trim().trimEnd('/')
    if (!url.contains("://")) url = "https://$url"
    url = url.removeSuffix("/index.php").trimEnd('/')
    return url
}
