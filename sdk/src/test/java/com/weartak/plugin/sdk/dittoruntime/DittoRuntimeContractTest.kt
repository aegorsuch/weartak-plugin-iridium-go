package com.weartak.plugin.sdk.dittoruntime

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.Parcelable
import com.weartak.plugin.sdk.aidl.IWearTakPlugin
import com.weartak.plugin.sdk.ditto.v1.DittoLeaseResultV1
import com.weartak.plugin.sdk.ditto.v1.IDittoHostControlV1
import com.weartak.plugin.sdk.dittoruntime.aidl.IDittoRuntimeListenerV1
import com.weartak.plugin.sdk.dittoruntime.aidl.IDittoRuntimeV1
import com.weartak.plugin.sdk.dittoruntime.model.DittoChatParcel
import com.weartak.plugin.sdk.dittoruntime.model.DittoCotParcel
import com.weartak.plugin.sdk.dittoruntime.model.DittoRuntimeResultParcel
import com.weartak.plugin.sdk.dittoruntime.model.DittoRuntimeStatusParcel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DittoRuntimeContractTest {
    private val session = Binder()
    private val cot = DittoCotParcel("<event uid=\"track\"/>")
    private val chat = DittoChatParcel("room", "msg-1", "Hello", 123L)
    private val status = DittoRuntimeStatusParcel(DittoRuntimeState.READY)
    private val ok = DittoRuntimeResultParcel(DittoRuntimeResultCode.OK, status)

    @Test
    fun parcelRoundTripsAllPayloadsAndFailures() {
        assertEquals(cot, roundTrip(cot))
        assertEquals(chat, roundTrip(chat))
        assertEquals(status, roundTrip(status))
        assertEquals(ok, roundTrip(ok))
        for (code in DittoRuntimeResultCode.INVALID_ARGUMENT..DittoRuntimeResultCode.INTERNAL_ERROR) {
            val failure = DittoRuntimeResultParcel(code)
            assertEquals(failure, roundTrip(failure))
        }
    }

    @Test
    fun proxyCarriesLeasePayloadsCallbacksAndStructuredFailures() {
        val runtime = RecordingRuntime()
        val proxy = IDittoRuntimeV1.Stub.asInterface(remote(runtime))
        val callback = RecordingListener()
        val listener = IDittoRuntimeListenerV1.Stub.asInterface(remote(callback))
        val host = object : IDittoHostControlV1.Stub() {
            override fun quiesceBundledEngine() = true
        }
        assertEquals(7L, proxy.acquire(session, host).generation)
        assertEquals(ok, proxy.getStatus(session, 7L))
        assertEquals(ok, proxy.start(session, 7L))
        assertEquals(ok, proxy.publishCot(session, 7L, cot))
        assertEquals(ok, proxy.sendChat(session, 7L, chat))
        assertEquals(ok, proxy.registerListener(session, 7L, listener))
        assertEquals(ok, proxy.unregisterListener(session, 7L, listener))
        assertEquals(ok, proxy.stop(session, 7L))
        assertEquals(7L, proxy.release(session, 7L).generation)
        assertEquals(listOf("status", "start", "cot", "chat", "register", "unregister", "stop"), runtime.calls)
        assertEquals(cot, runtime.cot)
        assertEquals(chat, runtime.chat)
        assertEquals(listener.asBinder(), runtime.listener)
        assertEquals(7, runtime.leases.size)
        runtime.leases.forEach { assertSame(session, it.first); assertEquals(7L, it.second) }

        listener.onStatus(session, 7L, status)
        listener.onCot(session, 7L, cot)
        listener.onChat(session, 7L, chat)
        assertEquals(listOf(status, cot, chat), callback.events)
        callback.leases.forEach { assertSame(session, it.first); assertEquals(7L, it.second) }

        runtime.result = DittoRuntimeResultParcel(DittoRuntimeResultCode.INACTIVE_LEASE)
        assertEquals(runtime.result, proxy.start(session, 8L))
    }

    @Test
    fun boundsRejectOversizeMalformedEmptyAndNegativeInputs() {
        assertTrue(DittoRuntimeValidator.isValidCot(DittoCotParcel("x".repeat(DittoRuntimeContract.MAX_COT_UTF8_BYTES))))
        assertFalse(DittoRuntimeValidator.isValidCot(DittoCotParcel("x".repeat(DittoRuntimeContract.MAX_COT_UTF8_BYTES + 1))))
        assertFalse(DittoRuntimeValidator.isValidCot(DittoCotParcel("")))
        assertFalse(DittoRuntimeValidator.isValidCot(DittoCotParcel("\uD800")))
        assertFalse(DittoRuntimeValidator.isValidCot(null))
        assertTrue(DittoRuntimeValidator.isValidChat(chat.copy(
            conversationId = "é".repeat(64),
            messageId = "x".repeat(128),
            text = "é".repeat(8192),
        )))
        assertFalse(DittoRuntimeValidator.isValidChat(chat.copy(conversationId = "é".repeat(65))))
        assertFalse(DittoRuntimeValidator.isValidChat(chat.copy(messageId = "x".repeat(129))))
        assertFalse(DittoRuntimeValidator.isValidChat(chat.copy(text = "é".repeat(8193))))
        assertFalse(DittoRuntimeValidator.isValidChat(chat.copy(text = "\uD800")))
        assertFalse(DittoRuntimeValidator.isValidChat(chat.copy(text = " ")))
        assertFalse(DittoRuntimeValidator.isValidChat(chat.copy(sentAtEpochMillis = -1)))
        assertFalse(DittoRuntimeValidator.isValidChat(null))
    }

    @Test
    fun legacyTransactionNumbersRemainStableAndPliMethodIsAppended() {
        val legacyMethods = listOf(
            "getPluginInfo", "getCapabilities", "getApiVersion", "getStatus",
            "initializePlugin", "initializePluginV2", "startPlugin", "stopPlugin", "shutdownPlugin",
            "registerHostCallback", "unregisterHostCallback", "getSettingsSchema", "getSettingsValues",
            "applySettings", "applySettingsWithResult", "onHostSettingsChanged", "getMainUiSchema",
            "getMainUiState", "invokeMainUiAction", "initializePluginV3",
        )
        legacyMethods.forEachIndexed { index, name ->
            val field = IWearTakPlugin.Stub::class.java.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
        val pliMethod = IWearTakPlugin.Stub::class.java.getDeclaredField("TRANSACTION_buildPliDetails")
        pliMethod.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + legacyMethods.size, pliMethod.getInt(null))
        assertNotEquals(IWearTakPlugin.Stub.DESCRIPTOR, IDittoRuntimeV1.Stub.DESCRIPTOR)
        assertNull(IDittoRuntimeV1.Stub.asInterface(null))
        val oldEndpoint = Binder().apply { attachInterface(null, IWearTakPlugin.Stub.DESCRIPTOR) }
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IDittoRuntimeV1.Stub.DESCRIPTOR)
            assertFalse(oldEndpoint.transact(IBinder.FIRST_CALL_TRANSACTION, data, reply, 0))
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun remote(target: Binder): IBinder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
            target.transact(code, data, reply, flags)
    }

    private inner class RecordingRuntime : IDittoRuntimeV1.Stub() {
        val calls = mutableListOf<String>()
        val leases = mutableListOf<Pair<IBinder, Long>>()
        var cot: DittoCotParcel? = null
        var chat: DittoChatParcel? = null
        var listener: IBinder? = null
        var result = ok

        override fun acquire(session: IBinder, host: IDittoHostControlV1): DittoLeaseResultV1 {
            assertSame(this@DittoRuntimeContractTest.session, session)
            assertTrue(host.quiesceBundledEngine())
            return DittoLeaseResultV1().apply { status = 1; generation = 7L }
        }
        override fun release(session: IBinder, generation: Long): DittoLeaseResultV1 {
            assertSame(this@DittoRuntimeContractTest.session, session)
            return DittoLeaseResultV1().apply { status = 3; this.generation = generation }
        }
        private fun record(name: String, session: IBinder, generation: Long): DittoRuntimeResultParcel {
            calls += name
            leases += session to generation
            return result
        }
        override fun getStatus(session: IBinder, generation: Long) = record("status", session, generation)
        override fun start(session: IBinder, generation: Long) = record("start", session, generation)
        override fun stop(session: IBinder, generation: Long) = record("stop", session, generation)
        override fun publishCot(session: IBinder, generation: Long, cot: DittoCotParcel): DittoRuntimeResultParcel {
            this.cot = cot
            return record("cot", session, generation)
        }
        override fun sendChat(session: IBinder, generation: Long, chat: DittoChatParcel): DittoRuntimeResultParcel {
            this.chat = chat
            return record("chat", session, generation)
        }
        override fun registerListener(session: IBinder, generation: Long, listener: IDittoRuntimeListenerV1): DittoRuntimeResultParcel {
            this.listener = listener.asBinder()
            return record("register", session, generation)
        }
        override fun unregisterListener(session: IBinder, generation: Long, listener: IDittoRuntimeListenerV1) =
            record("unregister", session, generation)
    }

    private class RecordingListener : IDittoRuntimeListenerV1.Stub() {
        val leases = mutableListOf<Pair<IBinder, Long>>()
        val events = mutableListOf<Parcelable>()
        override fun onStatus(session: IBinder, generation: Long, status: DittoRuntimeStatusParcel) {
            leases += session to generation
            events += status
        }
        override fun onCot(session: IBinder, generation: Long, cot: DittoCotParcel) {
            leases += session to generation
            events += cot
        }
        override fun onChat(session: IBinder, generation: Long, chat: DittoChatParcel) {
            leases += session to generation
            events += chat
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
