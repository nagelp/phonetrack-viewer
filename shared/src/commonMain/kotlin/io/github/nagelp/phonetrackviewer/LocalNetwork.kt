package io.github.nagelp.phonetrackviewer

/**
 * Android 17 lets an app connect to addresses in the local network (192.168.x.x and the
 * like) only with the user's permission. Without it the connection silently times out.
 * That matters for servers at home; servers on the internet are not affected.
 */
interface LocalNetwork {
    /** True if [serverUrl] is in the local network and the app may not reach it yet. */
    suspend fun needsPermission(serverUrl: String): Boolean
}
