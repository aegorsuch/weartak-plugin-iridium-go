package com.weartak.plugin.iridiumgo

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Process
import com.weartak.plugin.sdk.WearTakPluginContract
import com.weartak.plugin.sdk.aidl.IWearTakPluginControl
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleEvent
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleMachine
import com.weartak.plugin.sdk.model.PluginInitParcel
import com.weartak.plugin.sdk.model.PluginLifecycleState
import com.weartak.plugin.sdk.model.SettingsApplyMode
import com.weartak.plugin.sdk.pli.v1.PliDetailContractV1
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IridiumPluginBinderTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun binder() = IridiumPluginBinder(context, PluginLifecycleMachine().apply {
        dispatch(PluginLifecycleEvent.BIND_ATTACHED)
    })
    private fun control() = Proxy.newProxyInstance(
        IWearTakPluginControl::class.java.classLoader, arrayOf(IWearTakPluginControl::class.java),
    ) { _, _, _ -> null } as IWearTakPluginControl
    private fun init() = PluginInitParcel(context.packageName, Process.myUid(), BuildConfig.APPLICATION_ID)

    @Test fun unsupportedCapabilitiesStayDisabled() {
        val binder = binder()
        val capabilities = binder.getCapabilities()
        assertTrue(capabilities.externalMainActivity)
        assertFalse(capabilities.deviceIntegration)
        assertFalse(capabilities.cotReadyEvents)
        assertFalse(capabilities.hostedMainUi)
        assertTrue(binder.getStatus().message.contains("not available"))
        assertEquals(PliDetailContractV1.DISABLED,
            binder.buildPliDetails(Bundle()).getInt(PliDetailContractV1.KEY_STATUS))
        binder.dispose()
    }

    @Test fun lifecycleRejectsBadIdentityAndCannotStartAfterShutdown() {
        val binder = binder()
        assertThrows(SecurityException::class.java) {
            binder.initializePluginV2(init().copy(hostUid = Process.myUid() + 1), control(), null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            binder.initializePluginV2(init().copy(pluginIdExpected = "other"), control(), null)
        }
        assertEquals(PluginLifecycleState.BOUND, binder.getStatus().state)
        binder.initializePluginV2(init(), control(), null)
        binder.startPlugin()
        assertEquals(PluginLifecycleState.RUNNING, binder.getStatus().state)
        binder.stopPlugin()
        binder.shutdownPlugin()
        assertEquals(PluginLifecycleState.SHUTDOWN, binder.getStatus().state)
        assertThrows(IllegalStateException::class.java) { binder.startPlugin() }
    }

    @Test fun rejectsUnsupportedSettingsAndActions() {
        val binder = binder()
        assertTrue(binder.applySettingsWithResult(Bundle(), SettingsApplyMode.PARTIAL_PATCH).success)
        assertFalse(binder.applySettingsWithResult(Bundle().apply { putString("key", "value") }, 0).success)
        assertFalse(binder.applySettingsWithResult(null, 0).success)
        assertFalse(binder.applySettingsWithResult(Bundle(), 999).success)
        assertThrows(UnsupportedOperationException::class.java) { binder.invokeMainUiAction("send", Bundle()) }
        binder.dispose()
    }

    @Test fun serviceRequiresContractActionAndSignaturePermission() {
        val service = Robolectric.buildService(IridiumPluginService::class.java).create().get()
        assertNull(service.onBind(Intent("invalid")))
        val first = service.onBind(Intent(WearTakPluginContract.ACTION_PLUGIN_SERVICE))
        assertNotNull(first)
        service.onUnbind(Intent(WearTakPluginContract.ACTION_PLUGIN_SERVICE))
        assertNotSame(first, service.onBind(Intent(WearTakPluginContract.ACTION_PLUGIN_SERVICE)))
        val info = context.packageManager.getServiceInfo(
            ComponentName(context, IridiumPluginService::class.java), PackageManager.GET_META_DATA,
        )
        val expectedPermission = if (BuildConfig.DEBUG) {
            "com.weartak.wearos.dev.permission.BIND_PLUGIN"
        } else {
            WearTakPluginContract.PERMISSION_BIND_PLUGIN
        }
        assertEquals(expectedPermission, info.permission)
        service.onDestroy()
    }
}
