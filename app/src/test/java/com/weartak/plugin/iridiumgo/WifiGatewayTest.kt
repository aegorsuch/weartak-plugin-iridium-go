package com.weartak.plugin.iridiumgo

import android.content.Context
import android.net.ConnectivityManager
import android.net.IpPrefix
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.net.RouteInfo
import java.net.InetAddress
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WifiGatewayTest {
    private val manager get() = RuntimeEnvironment.getApplication()
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    @Before fun clearNetworks() {
        shadowOf(manager).clearAllNetworks()
    }

    private fun addWifi(id: Int, gateway: String?) {
        val network = ShadowNetwork.newInstance(id)
        val info = ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED,
            ConnectivityManager.TYPE_WIFI, 0, true, true)
        val shadow = shadowOf(manager)
        shadow.addNetwork(network, info)
        val capabilities = ShadowNetworkCapabilities.newInstance()
        shadowOf(capabilities).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        shadow.setNetworkCapabilities(network, capabilities)
        val properties = LinkProperties().apply { interfaceName = "wlan0" }
        if (gateway != null) {
            val route = ReflectionHelpers.callConstructor(
                RouteInfo::class.java,
                ClassParameter.from(IpPrefix::class.java, IpPrefix(InetAddress.getByName("0.0.0.0"), 0)),
                ClassParameter.from(InetAddress::class.java, InetAddress.getByName(gateway)),
                ClassParameter.from(String::class.java, "wlan0"),
            )
            properties.addRoute(route)
        }
        shadow.setLinkProperties(network, properties)
    }

    @Test fun reportsWifiGatewayWithoutClaimingDeviceIdentity() {
        addWifi(101, "192.0.2.1")
        val result = WifiGateway.inspect(manager) as WifiGateway.Result.Available
        assertEquals("192.0.2.1", result.address)
    }

    @Test fun reportsUnavailableAndDoesNotGuessBetweenNetworks() {
        assertSame(WifiGateway.Result.NoWifi, WifiGateway.inspect(manager))
        addWifi(101, null)
        assertSame(WifiGateway.Result.NoGateway, WifiGateway.inspect(manager))
        addWifi(102, "192.0.2.1")
        assertSame(WifiGateway.Result.MultipleWifi, WifiGateway.inspect(manager))
    }
}
