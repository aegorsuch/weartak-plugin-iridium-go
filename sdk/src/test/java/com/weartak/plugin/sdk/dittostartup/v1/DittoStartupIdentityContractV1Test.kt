package com.weartak.plugin.sdk.dittostartup.v1

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import com.weartak.plugin.sdk.community.v1.CommunityIdentityContract
import com.weartak.plugin.sdk.community.v1.ICommunityIdentityControlV1
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DittoStartupIdentityContractV1Test {
    private val session = Binder()
    private val nonce = ByteArray(DittoStartupIdentityContractV1.NONCE_BYTES) { (it + 1).toByte() }

    @Test
    fun proxyCarriesLeaseReadNonceAndDrainWithoutChangingLegacyDescriptor() {
        val service = RecordingControl()
        val proxy = IDittoStartupIdentityV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
                service.transact(code, data, reply, flags)
        })
        assertNotEquals(ICommunityIdentityControlV1.Stub.DESCRIPTOR, IDittoStartupIdentityV1.Stub.DESCRIPTOR)
        val response = proxy.readStartup(session, 7L, 1L)
        assertTrue(DittoStartupIdentityContractV1.isValidReadResult(response, 1L))
        assertArrayEquals(nonce, response.getByteArray(DittoStartupIdentityContractV1.KEY_NONCE))
        assertEquals(DittoStartupIdentityContractV1.INACTIVE_LEASE, proxy.beginDrain(session, 8L))
        assertEquals(DittoStartupIdentityContractV1.OK, proxy.beginDrain(session, 7L))
        assertEquals(DittoStartupIdentityContractV1.PENDING, proxy.finalizeRevoke(session, 7L))
        assertEquals(
            DittoStartupIdentityContractV1.INVALID_ARGUMENT,
            proxy.finishRead(session, 7L, 1L, ByteArray(nonce.size), DittoStartupIdentityContractV1.DISCARDED),
        )
        assertEquals(DittoStartupIdentityContractV1.PENDING, proxy.finalizeRevoke(session, 7L))
        assertEquals(
            DittoStartupIdentityContractV1.OK,
            proxy.finishRead(session, 7L, 1L, nonce, DittoStartupIdentityContractV1.DISCARDED),
        )
        assertEquals(
            DittoStartupIdentityContractV1.INVALID_ARGUMENT,
            proxy.finishRead(session, 7L, 1L, nonce, DittoStartupIdentityContractV1.DISCARDED),
        )
        assertEquals(DittoStartupIdentityContractV1.OK, proxy.finalizeRevoke(session, 7L))
        assertEquals(
            DittoStartupIdentityContractV1.INACTIVE_LEASE,
            proxy.readStartup(session, 7L, 2L).getInt(DittoStartupIdentityContractV1.KEY_CODE),
        )
        listOf("readStartup", "finishRead", "beginDrain", "finalizeRevoke").forEachIndexed { index, name ->
            val field = IDittoStartupIdentityV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
    }

    @Test
    fun readResultRejectsMalformedBoundsAndFailurePayloads() {
        val c = DittoStartupIdentityContractV1
        val valid = success(12L)
        assertTrue(c.isValidReadResult(valid, 12L))
        assertFalse(c.isValidReadResult(valid, 13L))
        assertFalse(c.isValidReadResult(valid, 0L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putString(c.KEY_UID, "x".repeat(513)) }, 12L))
        assertTrue(c.isValidReadResult(Bundle(valid).apply { putString(c.KEY_UID, "é".repeat(512)) }, 12L))
        assertTrue(c.isValidReadResult(Bundle(valid).apply { putString(c.KEY_UID, "\u0800".repeat(512)) }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putString(c.KEY_UID, "\uD800") }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putString(c.KEY_UID, "uid\n") }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putByteArray(c.KEY_NONCE, ByteArray(15)) }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putByteArray(c.KEY_NONCE, ByteArray(17)) }, 12L))
        assertTrue(c.isValidReadResult(Bundle(valid).apply {
            putString(c.KEY_IDENTITY, "x".repeat(CommunityIdentityContract.MAX_IDENTITY_LENGTH))
        }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply {
            putString(c.KEY_IDENTITY, "x".repeat(CommunityIdentityContract.MAX_IDENTITY_LENGTH + 1))
        }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putString(c.KEY_IDENTITY, "\uD800") }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putInt(c.KEY_READ_ID, 12) }, 12L))
        assertFalse(c.isValidReadResult(Bundle(valid).apply { putString("unexpected", "value") }, 12L))
        assertTrue(c.isValidReadResult(failure(c.INACTIVE_LEASE), 12L))
        assertFalse(c.isValidReadResult(failure(c.INACTIVE_LEASE).apply { putString(c.KEY_UID, "uid") }, 12L))
        assertFalse(c.isValidReadResult(failure(99), 12L))
        assertFalse(c.isValidReadResult(null, 12L))
    }

    private fun success(readId: Long) = Bundle().apply {
        putInt(DittoStartupIdentityContractV1.KEY_CODE, DittoStartupIdentityContractV1.OK)
        putLong(DittoStartupIdentityContractV1.KEY_READ_ID, readId)
        putString(DittoStartupIdentityContractV1.KEY_UID, "synthetic-uid")
        putString(DittoStartupIdentityContractV1.KEY_IDENTITY, "synthetic-identity")
        putByteArray(DittoStartupIdentityContractV1.KEY_NONCE, nonce)
    }

    private fun failure(code: Int) = Bundle().apply {
        putInt(DittoStartupIdentityContractV1.KEY_CODE, code)
    }

    /** Wire-only fake; not an authorization or production drain implementation. */
    private inner class RecordingControl : IDittoStartupIdentityV1.Stub() {
        private var draining = false
        private var outstanding = false
        private var highestReadId = 0L

        private fun active(actual: IBinder, generation: Long) = actual == session && generation == 7L

        override fun readStartup(actual: IBinder, generation: Long, readId: Long): Bundle {
            val c = DittoStartupIdentityContractV1
            if (!active(actual, generation) || draining) return failure(c.INACTIVE_LEASE)
            if (readId <= highestReadId || outstanding) return failure(c.INVALID_ARGUMENT)
            highestReadId = readId
            outstanding = true
            return success(readId)
        }

        override fun finishRead(
            actual: IBinder, generation: Long, readId: Long, supplied: ByteArray, disposition: Int,
        ): Int {
            val c = DittoStartupIdentityContractV1
            if (!active(actual, generation)) return c.INACTIVE_LEASE
            if (!outstanding || readId != highestReadId || !nonce.contentEquals(supplied) ||
                disposition !in c.USED..c.DISCARDED
            ) return c.INVALID_ARGUMENT
            outstanding = false
            return c.OK
        }

        override fun beginDrain(actual: IBinder, generation: Long): Int {
            if (!active(actual, generation)) return DittoStartupIdentityContractV1.INACTIVE_LEASE
            draining = true
            return DittoStartupIdentityContractV1.OK
        }

        override fun finalizeRevoke(actual: IBinder, generation: Long): Int {
            val c = DittoStartupIdentityContractV1
            if (!active(actual, generation)) return c.INACTIVE_LEASE
            return if (!draining || outstanding) c.PENDING else c.OK
        }
    }
}
