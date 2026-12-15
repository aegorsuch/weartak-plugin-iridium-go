package com.weartak.plugin.iridiumgo

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address

internal object WifiGateway {
    sealed class Result {
        data object NoWifi : Result()
        data object MultipleWifi : Result()
        data object NoGateway : Result()
        class Available(val address: String) : Result()
    }

    fun inspect(manager: ConnectivityManager): Result {
        val networks = manager.allNetworks.filter { network ->
            manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (networks.isEmpty()) return Result.NoWifi
        if (networks.size != 1) return Result.MultipleWifi
        val routes = manager.getLinkProperties(networks.single())?.routes.orEmpty()
        val gateways = routes.filter { it.isDefaultRoute && it.gateway is Inet4Address }
            .mapNotNull { it.gateway?.hostAddress }
            .distinct()
        return if (gateways.size == 1) Result.Available(gateways.single()) else Result.NoGateway
    }
}
