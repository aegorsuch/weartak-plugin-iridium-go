package com.weartak.plugin.sdk.pdltransfer.v1

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import com.weartak.plugin.sdk.pdltransfer.v1.PdlTransferContractV1 as C
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PdlTransferContractV1Test {
    private val nonce = ByteArray(C.NONCE_BYTES) { (it + 1).toByte() }

    @Test
    fun readShapePreservesInvalidCustomAndRejectsOversizeOrUnexpectedFields() {
        val valid = success("t1", C.CUSTOM, "")
        assertTrue(C.isValidReadResult(valid, "t1"))
        assertTrue(C.isValidReadResult(success("t1", C.CUSTOM, "invalid \uD800"), "t1"))
        assertTrue(C.isValidReadResult(success("t1", C.COMMUNITY, "x".repeat(C.MAX_IDENTITY_UTF16_UNITS)), "t1"))
        assertFalse(C.isValidReadResult(success("t1", C.CUSTOM, "x".repeat(C.MAX_IDENTITY_UTF16_UNITS + 1)), "t1"))
        assertFalse(C.isValidReadResult(valid, "other"))
        assertFalse(C.isValidReadResult(Bundle(valid).apply { putInt(C.KEY_SOURCE, 99) }, "t1"))
        assertFalse(C.isValidReadResult(Bundle(valid).apply { putByteArray(C.KEY_NONCE, ByteArray(15)) }, "t1"))
        assertFalse(C.isValidReadResult(Bundle(valid).apply { putString("extra", "value") }, "t1"))
        assertTrue(C.isValidReadResult(failure(C.CHANGED), "t1"))
        assertFalse(C.isValidReadResult(failure(C.CHANGED).apply { putString(C.KEY_IDENTITY, "") }, "t1"))
        assertFalse(C.isValidReadResult(failure(99), "t1"))
        assertFalse(C.isValidReadResult(valid, "bad\nid"))
        assertFalse(C.isValidTransferId("x".repeat(129)))
        assertFalse(C.isValidTransferId("\uD800"))
    }

    @Test
    fun proxyCarriesTransferAndNonceWithoutChangingLegacyInterfaces() {
        val service = RecordingTransfer()
        val flags = mutableListOf<Int>()
        val proxy = IPdlTransferV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flag: Int): Boolean {
                flags.add(flag)
                return service.transact(code, data, reply, flag)
            }
        })
        val first = proxy.read("s1", "t1")
        val retry = proxy.read("s1", "t1")
        assertTrue(C.isValidReadResult(first, "t1"))
        assertEquals("", first.getString(C.KEY_IDENTITY))
        assertArrayEquals(first.getByteArray(C.KEY_NONCE), retry.getByteArray(C.KEY_NONCE))
        assertEquals(C.BUSY, proxy.read("s1", "t2").getInt(C.KEY_CODE))
        assertEquals(C.INACTIVE_SESSION, proxy.acknowledge("old", "t1", nonce))
        assertEquals(C.INVALID_ARGUMENT, proxy.acknowledge("s1", "t1", ByteArray(C.NONCE_BYTES)))
        service.source = C.COMMUNITY
        assertEquals(C.CHANGED, proxy.acknowledge("s1", "t1", nonce))
        service.source = C.CUSTOM
        assertEquals(C.OK, proxy.acknowledge("s1", "t1", nonce))
        assertEquals(C.OK, proxy.acknowledge("s1", "t1", nonce))
        assertTrue(flags.all { it == 0 })
        listOf("read", "acknowledge").forEachIndexed { index, name ->
            val field = IPdlTransferV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
    }

    private fun success(transferId: String, source: Int, identity: String) = Bundle().apply {
        putInt(C.KEY_CODE, C.OK)
        putString(C.KEY_TRANSFER_ID, transferId)
        putInt(C.KEY_SOURCE, source)
        putString(C.KEY_IDENTITY, identity)
        putByteArray(C.KEY_NONCE, nonce)
    }

    private fun failure(code: Int) = Bundle().apply { putInt(C.KEY_CODE, code) }

    /** Wire-only fake; not authentication, secure storage or host selection logic. */
    private inner class RecordingTransfer : IPdlTransferV1.Stub() {
        var source = C.CUSTOM
        private var transfer: String? = null
        override fun read(sessionId: String, transferId: String): Bundle {
            if (sessionId != "s1") return failure(C.INACTIVE_SESSION)
            if (transfer != null && transfer != transferId) return failure(C.BUSY)
            transfer = transferId
            return success(transferId, C.CUSTOM, "")
        }
        override fun acknowledge(sessionId: String, transferId: String, supplied: ByteArray): Int {
            if (sessionId != "s1") return C.INACTIVE_SESSION
            if (transferId != transfer || !nonce.contentEquals(supplied)) return C.INVALID_ARGUMENT
            return if (source == C.CUSTOM) C.OK else C.CHANGED
        }
    }
}
