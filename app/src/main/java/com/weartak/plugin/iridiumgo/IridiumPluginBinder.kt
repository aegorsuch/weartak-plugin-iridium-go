package com.weartak.plugin.iridiumgo

import android.content.Context
import android.os.Binder
import android.os.Bundle
import com.weartak.plugin.sdk.WearTakPluginContract
import com.weartak.plugin.sdk.aidl.IWearTakHostCallback
import com.weartak.plugin.sdk.aidl.IWearTakPlugin
import com.weartak.plugin.sdk.aidl.IWearTakPluginControl
import com.weartak.plugin.sdk.binder.PluginHostNotifier
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleEvent
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleMachine
import com.weartak.plugin.sdk.lifecycle.PluginLifecycleTransition
import com.weartak.plugin.sdk.model.*
import com.weartak.plugin.sdk.pli.v1.PliDetailContractV1
import com.weartak.plugin.sdk.v2.aidl.IWearTakPluginHostControlV2
import com.weartak.plugin.sdk.v3.aidl.IWearTakPluginHostControlV3
import com.weartak.plugin.sdk.validation.ContractValidationResult
import com.weartak.plugin.sdk.validation.PluginMetadataValidator

class IridiumPluginBinder(
    private val context: Context,
    private val lifecycle: PluginLifecycleMachine,
) : IWearTakPlugin.Stub() {
    @Volatile private var callback: IWearTakHostCallback? = null

    override fun getPluginInfo() = PluginInfoParcel(
        BuildConfig.APPLICATION_ID, "Iridium GO!", BuildConfig.VERSION_NAME,
        BuildConfig.APPLICATION_ID, "Development shell; device integration unavailable",
    )
    override fun getApiVersion() = WearTakPluginContract.CONTRACT_API_VERSION
    override fun getCapabilities() = PluginCapabilitiesParcel(externalMainActivity = true)
    override fun getStatus() = PluginStatusParcel(lifecycle.snapshot(), context.getString(R.string.status))
    override fun getSettingsSchema() = SettingsSchemaParcel(title = "Iridium GO!")
    override fun getSettingsValues() = Bundle()
    override fun onHostSettingsChanged(hostSettings: HostSettingsParcel?) = Unit
    override fun getMainUiSchema() = PluginMainUiSchemaParcel()
    override fun getMainUiState() = Bundle()
    override fun buildPliDetails(snapshot: Bundle?) =
        PliDetailContractV1.providerResult(PliDetailContractV1.DISABLED)

    @Synchronized override fun initializePlugin(init: PluginInitParcel?, control: IWearTakPluginControl?) {
        initialize(init, control)
    }

    @Synchronized override fun initializePluginV2(
        init: PluginInitParcel?, control: IWearTakPluginControl?, controlV2: IWearTakPluginHostControlV2?,
    ) = initialize(init, control)

    @Synchronized override fun initializePluginV3(
        init: PluginInitParcel?, control: IWearTakPluginControl?,
        controlV2: IWearTakPluginHostControlV2?, controlV3: IWearTakPluginHostControlV3?,
    ) = initialize(init, control)

    private fun initialize(init: PluginInitParcel?, control: IWearTakPluginControl?) {
        check(!lifecycle.isShutdown()) { "Plugin binding is shut down" }
        requireNotNull(init) { "Host initialization required" }
        requireNotNull(control) { "Host control required" }
        require(PluginMetadataValidator.validateInitAgainstPlugin(init, BuildConfig.APPLICATION_ID)
            !is ContractValidationResult.Err) { "Invalid host initialization" }
        val uid = Binder.getCallingUid()
        if (init.hostUid != uid ||
            context.packageManager.getPackagesForUid(uid)?.contains(init.hostPackageName) != true) {
            throw SecurityException("Host identity does not match calling UID")
        }
        transition(PluginLifecycleEvent.INITIALIZED)
    }

    @Synchronized override fun startPlugin() = transition(PluginLifecycleEvent.HOST_STARTED)
    @Synchronized override fun stopPlugin() = transition(PluginLifecycleEvent.HOST_STOPPED)
    @Synchronized override fun shutdownPlugin() = dispose()

    @Synchronized fun dispose() {
        transition(PluginLifecycleEvent.HOST_SHUTDOWN)
        callback = null
    }

    @Synchronized override fun registerHostCallback(value: IWearTakHostCallback?) {
        check(!lifecycle.isShutdown()) { "Plugin binding is shut down" }
        requireNotNull(value) { "Host callback required" }
        callback = value
        transition(PluginLifecycleEvent.HOST_CALLBACK_REGISTERED)
    }

    @Synchronized override fun unregisterHostCallback(value: IWearTakHostCallback?) {
        if (callback?.asBinder() == value?.asBinder()) callback = null
    }

    override fun applySettings(values: Bundle?) {
        check(applySettingsWithResult(values, SettingsApplyMode.PARTIAL_PATCH).success) {
            "Iridium GO! has no hosted settings"
        }
    }

    @Synchronized override fun applySettingsWithResult(values: Bundle?, applyMode: Int): SettingsApplyResultParcel {
        check(!lifecycle.isShutdown()) { "Plugin binding is shut down" }
        val validMode = applyMode == SettingsApplyMode.PARTIAL_PATCH ||
            applyMode == SettingsApplyMode.FULL_REPLACEMENT ||
            applyMode == SettingsApplyMode.HOST_DRIVEN_RECOMPUTE
        val success = values != null && values.isEmpty && validMode
        return SettingsApplyResultParcel(
            success = success,
            applyMode = applyMode,
            errors = if (success) emptyList() else listOf(
                SettingsValidationErrorParcel(code = "UNSUPPORTED_SETTINGS", message = "No settings are available"),
            ),
        )
    }

    override fun invokeMainUiAction(actionId: String?, args: Bundle?) {
        throw UnsupportedOperationException("Hosted actions are not available")
    }

    private fun transition(event: PluginLifecycleEvent) {
        val outcome = lifecycle.dispatch(event)
        if (outcome is PluginLifecycleTransition.Rejected) {
            throw IllegalStateException(outcome.reason)
        }
        PluginHostNotifier.statusChanged("IridiumPlugin", callback, getStatus())
    }
}
