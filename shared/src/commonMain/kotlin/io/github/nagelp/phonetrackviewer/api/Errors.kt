package io.github.nagelp.phonetrackviewer.api

import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlinx.serialization.SerializationException

/** A short message for the user. Never contains credentials. */
fun describeError(e: Throwable): String = when (e) {
    is ResponseException -> when (e.response.status.value) {
        401 -> "The server didn't accept the login. Log out and log in again."
        404 -> "Not found on the server. Check the address, and that the PhoneTrack app is installed."
        else -> "The server answered with an error (${e.response.status})."
    }
    is HttpRequestTimeoutException -> "The server took too long to answer."
    is NotNextcloudException, is LoginTimeoutException -> e.message!!
    is SerializationException -> "The server sent an answer the app doesn't understand."
    else -> e.message ?: e::class.simpleName ?: "Unknown error"
}
