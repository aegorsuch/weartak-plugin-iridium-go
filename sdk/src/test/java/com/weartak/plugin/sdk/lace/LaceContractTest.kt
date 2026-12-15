package com.weartak.plugin.sdk.lace

import android.os.Binder
import android.os.Bundle
import android.os.Parcel
import android.os.Parcelable
import android.os.RemoteException
import com.weartak.plugin.sdk.lace.aidl.ILaceControlV1
import com.weartak.plugin.sdk.lace.model.LaceReportParcel
import com.weartak.plugin.sdk.lace.model.LaceResultCode
import com.weartak.plugin.sdk.lace.model.LaceResultParcel
import com.weartak.plugin.sdk.lace.model.LaceStateParcel
import com.weartak.plugin.sdk.model.PluginInitParcel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LaceContractTest {
    private val report = LaceReportParcel(
        "GREEN", "YELLOW", "RED", "BLACK", 0, 1, 98, 99,
        "water; <&> \"'\uD83D\uDE80", "", null,
    )

    @Test
    fun fullReportAndAuthoritativeStateRoundTrip() {
        val state = LaceStateParcel(Long.MAX_VALUE, report, 1_798_000_000_123L, true, true, "save-1")
        assertEquals(state, roundTrip(state))
        assertEquals(LaceResultParcel(true, LaceResultCode.OK, state), roundTrip(LaceResultParcel(true, LaceResultCode.OK, state)))
        assertEquals(LaceStateParcel(0, null, null, false, false, null), roundTrip(LaceStateParcel(0, null, null, false, false, null)))
    }

    @Test
    fun validationCoversBoundariesUnicodeAndPunctuation() {
        assertTrue(LaceContract.isValidReport(report))
        assertTrue(LaceContract.isValidNote(null))
        assertTrue(LaceContract.isValidNote("x".repeat(510) + "\uD83D\uDE80"))
        assertFalse(LaceContract.isValidNote("x".repeat(511) + "\uD83D\uDE80"))
        for (invalid in listOf("\uD83D", "\uDE80", "\u0000", "\n", "\u007F", "\u0085", "\uFFFE", "\uFFFF")) {
            assertFalse("Expected invalid note", LaceContract.isValidNote(invalid))
        }
        assertFalse(LaceContract.isValidReport(report.copy(liquid = "green")))
        assertFalse(LaceContract.isValidReport(report.copy(urgentWia = -1)))
        assertFalse(LaceContract.isValidReport(report.copy(kia = 100)))
        assertFalse(LaceContract.isValidReport(report.copy(ammoDetails = "\n")))
        assertTrue(LaceContract.isValidMutationId("abc-._123"))
        assertTrue(LaceContract.isValidMutationId("a".repeat(128)))
        for (id in listOf(null, "", "a".repeat(129), "with space", "é")) {
            assertFalse(LaceContract.isValidMutationId(id))
        }
    }

    @Test
    fun optionalCapabilityAndGeneratedProxyTransportAllOperations() {
        assertNull(roundTrip(PluginInitParcel("host", 123, "plugin")).hostExtras.getBinder(LaceContract.EXTRA_CONTROL))
        val host = RecordingHost()
        val extras = Bundle().apply {
            putBoolean(LaceContract.EXTRA_CAPABILITY, true)
            putBinder(LaceContract.EXTRA_CONTROL, host)
        }
        val init = roundTrip(PluginInitParcel("host", 123, "plugin", extras))
        assertTrue(init.hostExtras.getBoolean(LaceContract.EXTRA_CAPABILITY))
        assertEquals(host, ILaceControlV1.Stub.asInterface(init.hostExtras.getBinder(LaceContract.EXTRA_CONTROL)))
        val proxy = ILaceControlV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
                host.transact(code, data, reply, flags)
        })
        assertEquals(host.result, proxy.read())
        assertEquals(host.result, proxy.save(Long.MAX_VALUE, "save-1", report))
        assertEquals(listOf(Long.MAX_VALUE, "save-1", report), host.arguments)
        assertEquals(host.result, proxy.reset(3, "reset-1"))
        assertEquals(listOf(3L, "reset-1"), host.arguments)
        assertEquals(host.result, proxy.setActive(4, "active-1", false))
        assertEquals(listOf(4L, "active-1", false), host.arguments)
        host.result = LaceResultParcel(false, LaceResultCode.UNAUTHORIZED, null)
        assertEquals(host.result, proxy.read())
    }

    @Test(expected = RemoteException::class)
    fun transportFailureIsNotAcknowledged() {
        val proxy = ILaceControlV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                throw RemoteException("Disconnected host")
            }
        })
        proxy.read()
    }

    private class RecordingHost : ILaceControlV1.Stub() {
        var result = LaceResultParcel(true, LaceResultCode.OK, LaceStateParcel(0, null, null, false, false, null))
        var arguments: List<Any?>? = null
        override fun read() = result
        override fun save(expectedRevision: Long, mutationId: String?, report: LaceReportParcel?): LaceResultParcel {
            arguments = listOf(expectedRevision, mutationId, report)
            return result
        }
        override fun reset(expectedRevision: Long, mutationId: String?): LaceResultParcel {
            arguments = listOf(expectedRevision, mutationId)
            return result
        }
        override fun setActive(expectedRevision: Long, mutationId: String?, active: Boolean): LaceResultParcel {
            arguments = listOf(expectedRevision, mutationId, active)
            return result
        }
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
