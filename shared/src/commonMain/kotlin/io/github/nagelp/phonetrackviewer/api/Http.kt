package io.github.nagelp.phonetrackviewer.api

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.basicAuth
import io.ktor.client.request.header

/** The platform's HTTP engine (OkHttp on Android). */
internal expect fun httpEngine(): HttpClientEngineFactory<*>

/**
 * One HTTP client for the whole app. Ktor's functions are `suspend` functions: they wait
 * for the network without blocking the thread that calls them, so calling them from the
 * main (UI) thread is fine.
 */
fun createHttpClient(): HttpClient = HttpClient(httpEngine()) {
    // Throw an exception for 4xx/5xx answers instead of handing us an error page.
    expectSuccess = true
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        requestTimeoutMillis = 120_000
    }
    // Nextcloud shows this name on the login page and in the list of app passwords.
    install(UserAgent) { agent = "PhoneTrack Viewer" }
}

/** Adds what every authenticated Nextcloud request needs. */
internal fun HttpRequestBuilder.authenticate(account: Account) {
    basicAuth(account.loginName, account.appPassword)
    // Without this header Nextcloud's CSRF check rejects the request with 412.
    header("OCS-APIRequest", "true")
}
