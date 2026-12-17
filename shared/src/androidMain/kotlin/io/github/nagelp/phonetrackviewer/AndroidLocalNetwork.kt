package io.github.nagelp.phonetrackviewer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet6Address
import java.net.InetAddress

class AndroidLocalNetwork(private val context: Context) : LocalNetwork {

    override suspend fun needsPermission(serverUrl: String): Boolean {
        if (Build.VERSION.SDK_INT < 37) return false // only Android 17 and newer restrict this
        if (context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) ==
            PackageManager.PERMISSION_GRANTED
        ) return false
        val host = Url(serverUrl).host
        // A DNS lookup can take a moment: never on the main thread.
        return withContext(Dispatchers.IO) {
            try {
                InetAddress.getAllByName(host).any { it.isInLocalNetwork() }
            } catch (e: Exception) {
                false // unknown host: let the real request report the error
            }
        }
    }

    private fun InetAddress.isInLocalNetwork(): Boolean =
        isSiteLocalAddress || // 10.x, 172.16-31.x, 192.168.x
            isLinkLocalAddress || // 169.254.x, fe80::
            (this is Inet6Address && (address[0].toInt() and 0xfe) == 0xfc) // fc00::/7
}
