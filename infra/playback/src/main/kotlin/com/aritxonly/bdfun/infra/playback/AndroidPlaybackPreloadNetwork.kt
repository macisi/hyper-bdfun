package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

internal fun Context.allowsMediaPreload(): Boolean = runCatching {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return false
    val network = connectivity.activeNetwork ?: return false
    connectivity.getNetworkCapabilities(network)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
}.getOrDefault(false)

internal fun Context.watchMediaPreloadNetwork(onNetworkChanged: () -> Unit): AutoCloseable? {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return null
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = onNetworkChanged()
        override fun onLost(network: Network) = onNetworkChanged()
    }
    return runCatching {
        connectivity.registerDefaultNetworkCallback(callback)
        AutoCloseable { connectivity.unregisterNetworkCallback(callback) }
    }.getOrNull()
}
