package com.djassemb00.alphamusic.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks whether the active network actually reaches the internet
 * (R14 of the offline plan). [isOnline] flips live so screens can
 * degrade gracefully instead of showing raw stream errors.
 */
class ConnectivityObserver(context: Context) {

    private val connectivityManager: ConnectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val _isOnline = MutableStateFlow(currentOnline())

    /** True when the default network has NET_CAPABILITY_INTERNET. */
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()

        override fun onLost(network: Network) = refresh()
    }

    /** Starts listening; call once at app startup (safe to re-call). */
    fun start() {
        runCatching { connectivityManager.registerDefaultNetworkCallback(callback) }
    }

    /** True when the active network is metered (mobile data) (R18). */
    fun isMetered(): Boolean = connectivityManager.isActiveNetworkMetered

    private fun refresh() {
        _isOnline.value = currentOnline()
    }

    private fun currentOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
