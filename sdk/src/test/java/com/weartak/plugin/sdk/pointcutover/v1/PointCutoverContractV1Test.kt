package com.weartak.plugin.sdk.pointcutover.v1

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import com.weartak.plugin.sdk.activation.v1.ITransportReadinessV1
import com.weartak.plugin.sdk.activation.v1.TransportReadinessContractV1
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PointCutoverContractV1Test {
    private val nonce = ByteArray(PointCutoverContractV1.NONCE_BYTES) { (it + 1).toByte() }
    private val digest = ByteArray(PointCutoverContractV1.DIGEST_BYTES) { (it + 3).toByte() }

    @Test
    fun metadataRequiresExactTypesFieldsAndTransfer() {
        val pipe = ParcelFileDescriptor.createPipe()
        try {
            val valid = success(pipe[0])
            assertTrue(PointCutoverContractV1.isValidReadResult(valid, "transfer"))
            assertFalse(PointCutoverContractV1.isValidReadResult(valid, "other"))
            assertFalse(PointCutoverContractV1.isValidReadResult(valid, "\uD800"))
            assertFalse(validWith(valid) { putString("extra", "value") })
            assertFalse(validWith(valid) { remove(PointCutoverContractV1.KEY_PAYLOAD) })
            assertFalse(validWith(valid) { putInt(PointCutoverContractV1.KEY_LENGTH, 20) })
            assertFalse(validWith(valid) { putLong(PointCutoverContractV1.KEY_VERSION, 1) })
            assertFalse(validWith(valid) { putByteArray(PointCutoverContractV1.KEY_NONCE, ByteArray(15)) })
            assertFalse(validWith(valid) { putByteArray(PointCutoverContractV1.KEY_DIGEST, ByteArray(31)) })
            assertFalse(validWith(valid) { putString(PointCutoverContractV1.KEY_PAYLOAD, "not a descriptor") })

            val failure = Bundle().apply { putInt(PointCutoverContractV1.KEY_CODE, PointCutoverContractV1.CHANGED) }
            assertTrue(PointCutoverContractV1.isValidReadResult(failure, "transfer"))
            failure.putString(PointCutoverContractV1.KEY_TRANSFER_ID, "transfer")
            assertFalse(PointCutoverContractV1.isValidReadResult(failure, "transfer"))
            assertFalse(validWith(valid) { putInt(PointCutoverContractV1.KEY_CODE, 11) })
        } finally {
            pipe.forEach { it.close() }
        }
    }

    @Test
    fun metadataEnforcesCountAndFrameBounds() {
        val pipe = ParcelFileDescriptor.createPipe()
        try {
            val valid = success(pipe[0])
            assertFalse(validWith(valid) { putInt(PointCutoverContractV1.KEY_LOCAL_COUNT, 4097) })
            assertFalse(validWith(valid) { putInt(PointCutoverContractV1.KEY_WATERMARK_COUNT, -1) })
            assertFalse(validWith(valid) { putLong(PointCutoverContractV1.KEY_LENGTH, 19L) })
            assertFalse(validWith(valid) { putLong(PointCutoverContractV1.KEY_LENGTH, 21L) })
            val maximum = Bundle(valid).apply {
                putInt(PointCutoverContractV1.KEY_LOCAL_COUNT, 4096)
                putInt(PointCutoverContractV1.KEY_WATERMARK_COUNT, 8192)
                putLong(PointCutoverContractV1.KEY_LENGTH, PointCutoverContractV1.MAX_FRAME_BYTES.toLong())
            }
            assertTrue(PointCutoverContractV1.isValidReadResult(maximum, "transfer"))
            assertFalse(validWith(maximum) {
                putLong(PointCutoverContractV1.KEY_LENGTH, PointCutoverContractV1.MAX_FRAME_BYTES.toLong() + 1)
            })
        } finally {
            pipe.forEach { it.close() }
        }
    }

    @Test
    fun binderProxiesPreserveMetadataAndTransactionOrder() {
        val pipe = ParcelFileDescriptor.createPipe()
        val observedFlags = mutableListOf<Int>()
        val service = object : IPointCutoverV1.Stub() {
            override fun read(sessionId: String, transferId: String): Bundle {
                assertEquals("session", sessionId)
                assertEquals("transfer", transferId)
                return success(pipe[0])
            }

            override fun acknowledge(sessionId: String, transferId: String, suppliedNonce: ByteArray): Int {
                assertEquals("session", sessionId)
                assertEquals("transfer", transferId)
                assertArrayEquals(nonce, suppliedNonce)
                return PointCutoverContractV1.OK
            }
        }
        val remote = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                observedFlags.add(flags)
                return service.transact(code, data, reply, flags)
            }
        }
        val proxy = IPointCutoverV1.Stub.asInterface(remote)
        try {
            val received = proxy.read("session", "transfer")
            assertTrue(PointCutoverContractV1.isValidReadResult(received, "transfer"))
            assertArrayEquals(nonce, received.getByteArray(PointCutoverContractV1.KEY_NONCE))
            assertArrayEquals(digest, received.getByteArray(PointCutoverContractV1.KEY_DIGEST))
            assertEquals(PointCutoverContractV1.OK, proxy.acknowledge("session", "transfer", nonce))
            @Suppress("DEPRECATION")
            (received.get(PointCutoverContractV1.KEY_PAYLOAD) as ParcelFileDescriptor).close()
            assertEquals(listOf(0, 0), observedFlags)
            assertTransaction(IPointCutoverV1.Stub::class.java, "read", 0)
            assertTransaction(IPointCutoverV1.Stub::class.java, "acknowledge", 1)
        } finally {
            pipe.forEach { it.close() }
        }

        val readiness = object : ITransportReadinessV1.Stub() {
            override fun promote(sessionId: String): Int {
                assertEquals("session", sessionId)
                return TransportReadinessContractV1.READY
            }
        }
        val readinessProxy = ITransportReadinessV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int) =
                readiness.transact(code, data, reply, flags)
        })
        assertEquals(TransportReadinessContractV1.READY, readinessProxy.promote("session"))
        assertTransaction(ITransportReadinessV1.Stub::class.java, "promote", 0)
    }

    private fun success(descriptor: ParcelFileDescriptor) = Bundle().apply {
        putInt(PointCutoverContractV1.KEY_CODE, PointCutoverContractV1.OK)
        putInt(PointCutoverContractV1.KEY_VERSION, PointCutoverContractV1.VERSION)
        putString(PointCutoverContractV1.KEY_TRANSFER_ID, "transfer")
        putByteArray(PointCutoverContractV1.KEY_NONCE, nonce.copyOf())
        putParcelable(PointCutoverContractV1.KEY_PAYLOAD, descriptor)
        putLong(PointCutoverContractV1.KEY_LENGTH, PointCutoverContractV1.FRAME_HEADER_BYTES.toLong())
        putInt(PointCutoverContractV1.KEY_LOCAL_COUNT, 0)
        putInt(PointCutoverContractV1.KEY_WATERMARK_COUNT, 0)
        putByteArray(PointCutoverContractV1.KEY_DIGEST, digest.copyOf())
    }

    private fun validWith(bundle: Bundle, edit: Bundle.() -> Unit): Boolean =
        PointCutoverContractV1.isValidReadResult(Bundle(bundle).apply(edit), "transfer")

    private fun assertTransaction(stub: Class<*>, name: String, offset: Int) {
        val field = stub.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
