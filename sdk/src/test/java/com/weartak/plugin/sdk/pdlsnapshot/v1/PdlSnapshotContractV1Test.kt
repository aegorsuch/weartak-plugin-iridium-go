package com.weartak.plugin.sdk.pdlsnapshot.v1

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PdlSnapshotContractV1Test {
    private val nonce = ByteArray(16) { it.toByte() }

    @Test
    fun snapshotPreservesNullEmptyInvalidAndBounds() {
        val snapshot = result()
        assertTrue(valid(snapshot))
        assertTrue(check(snapshot) { putString("customIdentity", "") })
        assertTrue(check(snapshot) { putString("customIdentity", "\uD800") })
        assertTrue(check(snapshot) { putString("communityIdentity", "x".repeat(16384)) })
        assertFalse(check(snapshot) { putString("communityIdentity", "x".repeat(16385)) })
        assertFalse(check(snapshot) { putString("customIdentity", "x".repeat(16385)) })
        assertFalse(check(snapshot) { remove("customIdentity") })
        assertFalse(check(snapshot) { putInt("customIdentity", 0) })
        assertFalse(check(snapshot) { putString("communityIdentity", null) })
        assertFalse(check(snapshot) { putInt("enabled", 1) })
        assertFalse(check(snapshot) { putInt("source", 3) })
        assertFalse(check(snapshot) { putByteArray("nonce", ByteArray(15)) })
        assertFalse(check(snapshot) { putString("extra", "value") })
        assertFalse(PdlSnapshotContractV1.isValidReadResult(snapshot, "other"))
        val failure = Bundle().apply { putInt("code", PdlSnapshotContractV1.CHANGED) }
        assertTrue(valid(failure))
        failure.putString("transferId", "transfer")
        assertFalse(valid(failure))
    }

    @Test
    fun proxyPreservesNullAndOriginalUtf16AndTransactionOrder() {
        val observed = mutableListOf<Int>()
        val service = object : IPdlSnapshotV1.Stub() {
            override fun read(sessionId: String, transferId: String): Bundle {
                assertEquals("session", sessionId)
                assertEquals("transfer", transferId)
                return result().apply { putString("communityIdentity", "\uD800") }
            }

            override fun acknowledge(sessionId: String, transferId: String, value: ByteArray): Int {
                assertEquals("session", sessionId)
                assertEquals("transfer", transferId)
                assertArrayEquals(nonce, value)
                return PdlSnapshotContractV1.OK
            }
        }
        val proxy = IPdlSnapshotV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                observed.add(flags)
                return service.transact(code, data, reply, flags)
            }
        })
        val received = proxy.read("session", "transfer")
        assertTrue(valid(received))
        assertTrue(received.containsKey("customIdentity"))
        assertNull(received.getString("customIdentity"))
        assertEquals("\uD800", received.getString("communityIdentity"))
        assertEquals(PdlSnapshotContractV1.OK, proxy.acknowledge("session", "transfer", nonce))
        assertEquals(listOf(0, 0), observed)
        assertTransaction("read", 0)
        assertTransaction("acknowledge", 1)
    }

    private fun result() = Bundle().apply {
        putInt("code", PdlSnapshotContractV1.OK)
        putString("transferId", "transfer")
        putBoolean("enabled", false)
        putInt("source", PdlSnapshotContractV1.CUSTOM)
        putString("communityIdentity", "")
        putString("customIdentity", null)
        putByteArray("nonce", nonce.copyOf())
    }

    private fun valid(value: Bundle) = PdlSnapshotContractV1.isValidReadResult(value, "transfer")
    private fun check(original: Bundle, edit: Bundle.() -> Unit) = valid(Bundle(original).apply(edit))
    private fun assertTransaction(name: String, offset: Int) {
        val field = IPdlSnapshotV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
