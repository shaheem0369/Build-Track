package com.shaheem.buildtrack.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks only the default route. A late lost/capabilities event for Wi-Fi cannot invalidate mobile. */
internal class DefaultInternetState<T> {
    private var network: T? = null
    var online = false
        private set
    @Synchronized fun available(value: T) { network = value; online = false }
    @Synchronized fun capabilities(value: T, internet: Boolean, validated: Boolean) {
        if (network == value) online = internet && validated
    }
    @Synchronized fun lost(value: T) { if (network == value) { network = null; online = false } }
}

class InternetMonitor(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val state = DefaultInternetState<Network>()
    private val value = MutableStateFlow(false)
    val online = value.asStateFlow()
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { state.available(network); publish() }
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            state.capabilities(network, capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            publish()
        }
        override fun onLost(network: Network) { state.lost(network); publish() }
    }
    private fun publish() { value.value = state.online }
    init {
        manager.activeNetwork?.let { network ->
            state.available(network)
            manager.getNetworkCapabilities(network)?.let {
                state.capabilities(network, it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                    it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            }
            publish()
        }
        manager.registerDefaultNetworkCallback(callback)
    }
}
