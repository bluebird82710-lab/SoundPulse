package com.example.network

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.provider.Settings
import com.example.data.PrivateDnsStatus

/**
 * Monitors active network [LinkProperties] to detect whether Android Private DNS
 * (DNS-over-TLS) is enabled. Non-root Android apps cannot silently disable system
 * Private DNS, so this monitor reports real state and launches system Network settings.
 */
class PrivateDnsMonitor(
    context: Context,
    private val onChanged: (PrivateDnsStatus) -> Unit
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            inspectCurrent()
        }

        override fun onLost(network: Network) {
            onChanged(
                PrivateDnsStatus(
                    isPrivateDnsActive = false,
                    serverName = null,
                    isNetworkConnected = false,
                    checkedAtMillis = System.currentTimeMillis()
                )
            )
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            report(linkProperties, connected = true)
        }
    }

    fun start() {
        if (registered) return
        inspectCurrent()
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(callback)
            registered = true
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        registered = false
    }

    fun inspectCurrent(): PrivateDnsStatus {
        val status = runCatching {
            val active = connectivityManager.activeNetwork
            val caps = active?.let { connectivityManager.getNetworkCapabilities(it) }
            val connected = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            val props = active?.let { connectivityManager.getLinkProperties(it) }
            buildStatus(props, connected)
        }.getOrDefault(
            PrivateDnsStatus(
                isPrivateDnsActive = false,
                serverName = null,
                isNetworkConnected = false,
                checkedAtMillis = System.currentTimeMillis()
            )
        )
        onChanged(status)
        return status
    }

    private fun report(props: LinkProperties?, connected: Boolean) {
        onChanged(buildStatus(props, connected))
    }

    private fun buildStatus(props: LinkProperties?, connected: Boolean): PrivateDnsStatus {
        val isActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            props?.isPrivateDnsActive == true
        } else {
            false
        }
        val host = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            props?.privateDnsServerName
        } else {
            null
        }
        return PrivateDnsStatus(
            isPrivateDnsActive = isActive,
            serverName = host,
            isNetworkConnected = connected,
            checkedAtMillis = System.currentTimeMillis()
        )
    }

    companion object {
        fun openPrivateDnsSettings(context: Context): Boolean {
            val candidates = listOf(
                Intent(Settings.ACTION_WIRELESS_SETTINGS),
                Intent(Settings.ACTION_SETTINGS)
            )
            for (intent in candidates) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(intent) }.isSuccess) return true
            }
            return false
        }
    }
}
