package com.weartak.plugin.sdk.point.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import com.weartak.plugin.sdk.point.v1.PointContractV1 as C
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PointContractV1Test {
    private val revision = "a".repeat(64)
    private val outbound = PointOperationV1(
        direction = C.HOST_TO_PLUGIN,
        kind = C.UPSERT,
        operationId = "op-1",
        peer = null,
        owner = "owner",
        pointUid = "point",
        revision = null,
        eventTimeMillis = 123,
        deletedAtMillis = 0,
        authorCallsign = "Alpha",
        payloadKind = C.PAYLOAD_COT_UTF8,
        payloadLength = C.MAX_COT_BYTES,
    )
    private val inboundDelete = outbound.copy(
        direction = C.PLUGIN_TO_HOST,
        kind = C.DELETE,
        peer = "peer",
        revision = revision,
        deletedAtMillis = 124,
        authorCallsign = null,
        payloadKind = C.PAYLOAD_NONE,
        payloadLength = 0,
    )

    @Test
    fun directionalPayloadsAndBoundsFailClosed() {
        assertTrue(C.isValidOperation(outbound, true))
        assertFalse(C.isValidOperation(outbound, false))
        assertFalse(C.isValidOperation(outbound.copy(payloadLength = C.MAX_COT_BYTES + 1), true))
        assertFalse(C.isValidOperation(outbound.copy(payloadLength = 0), true))
        assertFalse(C.isValidOperation(outbound.copy(peer = "untrusted"), true))
        assertFalse(C.isValidOperation(outbound.copy(authorCallsign = null), true))
        assertTrue(C.isValidOperation(inboundDelete, false))
        assertFalse(C.isValidOperation(inboundDelete, true))
        assertFalse(C.isValidOperation(inboundDelete.copy(peer = null), false))
        assertFalse(C.isValidOperation(inboundDelete.copy(deletedAtMillis = 122), false))
        assertFalse(C.isValidOperation(inboundDelete.copy(revision = null), false))
        assertFalse(C.isValidOperation(inboundDelete.copy(revision = "A".repeat(64)), false))
        val localDelete = inboundDelete.copy(
            direction = C.HOST_TO_PLUGIN,
            peer = null,
            payloadKind = C.PAYLOAD_POINT_RECORD_JSON_V1,
            payloadLength = C.MAX_POINT_RECORD_BYTES,
        )
        assertTrue(C.isValidOperation(localDelete, true))
        assertFalse(C.isValidOperation(localDelete.copy(payloadLength = C.MAX_POINT_RECORD_BYTES + 1), true))
        assertFalse(C.isValidOperation(localDelete.copy(payloadKind = C.PAYLOAD_NONE, payloadLength = 0), false))
    }

    @Test
    fun identifiersUnicodeAndTimeAreBounded() {
        assertTrue(C.isValidOperation(outbound.copy(pointUid = "\u0800".repeat(512)), true))
        assertFalse(C.isValidOperation(outbound.copy(pointUid = "a".repeat(513)), true))
        assertFalse(C.isValidOperation(outbound.copy(owner = "\uD800"), true))
        assertFalse(C.isValidOperation(outbound.copy(operationId = "bad\nid"), true))
        assertFalse(C.isValidOperation(outbound.copy(operationId = "a".repeat(129)), true))
        assertFalse(C.isValidOperation(outbound.copy(eventTimeMillis = 0), true))
        assertFalse(C.isValidOperation(outbound.copy(eventTimeMillis = C.MAX_EPOCH_MILLIS + 1), true))
    }

    @Test
    fun resultsDistinguishLocalDurableAndProtected() {
        assertTrue(C.isValidResult(outbound, PointResultV1(C.LOCAL_PROCESSED, revision)))
        assertTrue(C.isValidResult(outbound, PointResultV1(C.DURABLE_COMMITTED, revision)))
        assertTrue(C.isValidResult(outbound.copy(revision = revision), PointResultV1(C.LOCAL_PROCESSED, revision)))
        assertFalse(C.isValidResult(outbound.copy(revision = revision), PointResultV1(C.LOCAL_PROCESSED, "b".repeat(64))))
        assertFalse(C.isValidResult(outbound, PointResultV1(C.LOCAL_PROCESSED)))
        assertFalse(C.isValidResult(outbound, PointResultV1(C.RETRYABLE, revision)))
        assertFalse(C.isValidResult(outbound, PointResultV1(C.LOCAL_POINT_PROTECTED)))
        assertTrue(C.isValidResult(inboundDelete, PointResultV1(C.LOCAL_POINT_PROTECTED)))
        assertTrue(C.isValidResult(inboundDelete, PointResultV1(C.UNKNOWN)))
        assertFalse(C.isValidResult(inboundDelete, PointResultV1(99)))
        assertFalse(outbound.toString().contains("owner"))
        assertFalse(PointResultV1(C.LOCAL_PROCESSED, revision).toString().contains(revision))
    }

    @Test
    fun synchronousProxiesPreserveParcelsAndTransactionOrder() {
        var observed: PointOperationV1? = null
        val endpoint = object : IPointEndpointV1.Stub() {
            override fun apply(sessionId: String, operation: PointOperationV1, payload: ParcelFileDescriptor?): PointResultV1 {
                assertEquals("s1", sessionId)
                assertNotNull(payload)
                observed = operation
                return PointResultV1(C.LOCAL_PROCESSED, revision)
            }
        }
        val seenFlags = mutableListOf<Int>()
        val proxy = IPointEndpointV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                seenFlags.add(flags)
                return endpoint.transact(code, data, reply, flags)
            }
        })
        val pipe = ParcelFileDescriptor.createPipe()
        try {
            assertEquals(PointResultV1(C.LOCAL_PROCESSED, revision), proxy.apply("s1", outbound, pipe[0]))
            assertEquals(outbound, observed)
            assertEquals(listOf(0), seenFlags)
        } finally {
            pipe.forEach { it.close() }
        }
        val host = object : IPointHostV1.Stub() {
            override fun register(sessionId: String, plugin: IPointEndpointV1): Int {
                assertEquals("s1", sessionId)
                assertNotNull(plugin)
                return C.REGISTERED
            }
            override fun apply(sessionId: String, operation: PointOperationV1, payload: ParcelFileDescriptor?) =
                PointResultV1(C.RETRYABLE)
        }
        val hostProxy = IPointHostV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int) =
                host.transact(code, data, reply, flags)
        })
        assertEquals(C.REGISTERED, hostProxy.register("s1", endpoint))
        assertEquals(PointResultV1(C.RETRYABLE), hostProxy.apply("s1", inboundDelete, null))
        assertTransaction(IPointHostV1.Stub::class.java, "register", 0)
        assertTransaction(IPointHostV1.Stub::class.java, "apply", 1)
        assertTransaction(IPointEndpointV1.Stub::class.java, "apply", 0)
    }

    private fun assertTransaction(stub: Class<*>, name: String, offset: Int) {
        val field = stub.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
