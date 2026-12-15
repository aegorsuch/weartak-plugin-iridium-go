package com.weartak.plugin.sdk.ppg.v1

import android.os.Binder
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import com.weartak.plugin.sdk.model.PluginInitParcel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PpgContractV1Test {
    @Test
    fun legacyAndVersionedInitializationKeepExistingParcelLayout() {
        val legacy = roundTrip(PluginInitParcel("host", 123, "crm"))
        assertEquals(0, legacy.hostExtras.getInt(PpgContractV1.EXTRA_VERSION))
        assertNull(legacy.hostExtras.getBinder(PpgContractV1.EXTRA_CONTROL))

        val host = RecordingHost()
        val extras = Bundle().apply {
            putInt(PpgContractV1.EXTRA_VERSION, PpgContractV1.VERSION)
            putBinder(PpgContractV1.EXTRA_CONTROL, host)
        }
        val init = roundTrip(PluginInitParcel("host", 123, "crm", extras))
        assertEquals(PpgContractV1.VERSION, init.hostExtras.getInt(PpgContractV1.EXTRA_VERSION))
        assertSame(host, IPpgHostV1.Stub.asInterface(init.hostExtras.getBinder(PpgContractV1.EXTRA_CONTROL)))
    }

    @Test
    fun rawSamplesAndUnavailableEmissionRoundTripInOrder() {
        val sample = PpgSampleV1(1234f, 123L, true, true, 1_798_000_000_123L, null)
        val unavailable = PpgSampleV1(null, 124L, false, false, 1_798_000_000_124L, "not worn")
        val batch = PpgBatchV1("crm-1", 0L, listOf(sample, unavailable))
        assertEquals(batch, roundTrip(batch))
        val state = PpgStateV1("crm-1", PpgContractV1.STATE_NOT_WORN,
            PpgContractV1.SOURCE_SAMSUNG_PPG_ON_DEMAND, PpgContractV1.NOT_WORN, "not worn")
        assertEquals(state, roundTrip(state))
    }

    @Test
    fun generatedProxiesCarrySubscriptionAndCallbacks() {
        val host = RecordingHost()
        val control = IPpgHostV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
                host.transact(code, data, reply, flags)
        })
        val callback = RecordingCallback()
        assertEquals(PpgContractV1.OK, control.subscribe("crm-1", callback))
        assertEquals("crm-1", host.subscriptionId)
        val callbackProxy = IPpgCallbackV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
                callback.transact(code, data, reply, flags)
        })
        val state = PpgStateV1("crm-1", PpgContractV1.SAMPLING,
            PpgContractV1.SOURCE_SAMSUNG_PPG_ON_DEMAND, PpgContractV1.WORN, null)
        val batch = PpgBatchV1("crm-1", 0L, listOf(PpgSampleV1(42f, 99L, true, true, 100L, null)))
        callbackProxy.onState(state)
        callbackProxy.onSamples(batch)
        assertEquals(state, callback.state)
        assertEquals(batch, callback.batch)
        assertEquals(PpgContractV1.OK, control.unsubscribe("crm-1"))
        assertEquals("crm-1", host.unsubscribed)
    }

    private class RecordingHost : IPpgHostV1.Stub() {
        var subscriptionId: String? = null
        var unsubscribed: String? = null

        override fun subscribe(subscriptionId: String?, callback: IPpgCallbackV1?): Int {
            this.subscriptionId = subscriptionId
            return PpgContractV1.OK
        }

        override fun unsubscribe(subscriptionId: String?): Int {
            unsubscribed = subscriptionId
            return PpgContractV1.OK
        }
    }

    private class RecordingCallback : IPpgCallbackV1.Stub() {
        var state: PpgStateV1? = null
        var batch: PpgBatchV1? = null
        override fun onState(state: PpgStateV1) { this.state = state }
        override fun onSamples(batch: PpgBatchV1) { this.batch = batch }
    }

    private inline fun <reified T : Parcelable> roundTrip(value: T): T {
        val parcel = Parcel.obtain()
        return try {
            value.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            @Suppress("UNCHECKED_CAST")
            val creator = value::class.java.getField("CREATOR").get(null) as Parcelable.Creator<T>
            creator.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }
}
