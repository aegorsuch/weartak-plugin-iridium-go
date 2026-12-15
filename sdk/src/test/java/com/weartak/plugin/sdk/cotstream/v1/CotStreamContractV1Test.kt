package com.weartak.plugin.sdk.cotstream.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import kotlinx.parcelize.parcelableCreator
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CotStreamContractV1Test {
    private val digest = ByteArray(32) { it.toByte() }

    @Test
    fun directionsBoundsAndUnicode() {
        val host = message()
        val remote = host.copy(
            origin = CotStreamContractV1.PLUGIN_REMOTE,
            deadlineEpochMillis = null,
            peer = "peer",
        )
        assertTrue(valid(host, true))
        assertTrue(valid(remote, false))
        assertFalse(valid(host, false))
        assertFalse(valid(remote, true))
        assertFalse(valid(remote.copy(peer = null), false))
        assertFalse(valid(remote.copy(deadlineEpochMillis = 1), false))
        assertFalse(valid(host.copy(deadlineEpochMillis = null), true))
        assertFalse(valid(host.copy(deadlineEpochMillis = 0), true))
        assertFalse(valid(host.copy(deadlineEpochMillis = CotStreamContractV1.MAX_EPOCH_MILLIS + 1), true))
        assertTrue(valid(host.copy(sentAtEpochMillis = 0), true))
        assertFalse(valid(host.copy(sentAtEpochMillis = -1), true))
        assertFalse(valid(host.copy(sentAtEpochMillis = CotStreamContractV1.MAX_EPOCH_MILLIS + 1), true))
        assertFalse(valid(host.copy(category = 4), true))
        assertFalse(valid(host.copy(payloadKind = 2), true))
        assertFalse(valid(host.copy(payloadLength = 0), true))
        assertTrue(valid(host.copy(payloadLength = 262144), true))
        assertFalse(valid(host.copy(payloadLength = 262145), true))
        assertFalse(valid(host.copy(digest = ByteArray(31)), true))
        assertTrue(valid(host.copy(senderUid = "\u0800".repeat(512)), true))
        assertFalse(valid(host.copy(senderUid = "\u0800".repeat(513)), true))
        assertFalse(valid(host.copy(peer = "\uD800"), true))
        assertFalse(valid(host.copy(senderCallsign = "\u0000"), true))
        assertFalse(valid(host.copy(workspaceId = ""), true))
        assertTrue(valid(host.copy(messageId = "x".repeat(128)), true))
        assertFalse(valid(host.copy(messageId = "x".repeat(129)), true))
        assertFalse(valid(host.copy(channelId = "\u0800".repeat(43)), true))
    }

    @Test
    fun resultsRequireCorrelationAndKnownCodes() {
        assertTrue(CotStreamContractV1.isValidResult("message", CotStreamResultV1(CotStreamContractV1.INVALID_ARGUMENT, null)))
        assertTrue(CotStreamContractV1.isValidResult("message", CotStreamResultV1(CotStreamContractV1.DUPLICATE, "message")))
        assertFalse(CotStreamContractV1.isValidResult("message", CotStreamResultV1(CotStreamContractV1.LOCAL_PROCESSED, null)))
        assertFalse(CotStreamContractV1.isValidResult("message", CotStreamResultV1(CotStreamContractV1.CONFLICT, "other")))
        assertFalse(CotStreamContractV1.isValidResult("message", CotStreamResultV1(10, "message")))
    }

    @Test
    fun parcelRoundTripRetainsNullableFieldsAndDigest() {
        val original = message().copy(
            recipientUid = null,
            senderCallsign = "callsign",
            workspaceId = "workspace",
            externalId = "external",
            sentAtEpochMillis = 100L,
            peer = "peer",
            source = "source",
        )
        val parcel = Parcel.obtain()
        try {
            original.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            val read = parcelableCreator<CotStreamMessageV1>().createFromParcel(parcel)
            assertEquals(original.copy(digest = read.digest), read)
            assertArrayEquals(digest, read.digest)
            assertTrue(valid(read, true))
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun bothBinderProxiesPreserveArgumentsAndTransactionOrder() {
        val descriptors = ParcelFileDescriptor.createPipe()
        val flags = mutableListOf<Int>()
        val endpoint = object : ICotStreamEndpointV1.Stub() {
            override fun send(sessionId: String, message: CotStreamMessageV1, payload: ParcelFileDescriptor): CotStreamResultV1 {
                assertEquals("session", sessionId)
                assertTrue(valid(message, true))
                assertArrayEquals(digest, message.digest)
                payload.close()
                return CotStreamResultV1(CotStreamContractV1.ADMITTED_VOLATILE, message.messageId)
            }
        }
        val host = object : ICotStreamHostV1.Stub() {
            override fun register(sessionId: String, supplied: ICotStreamEndpointV1): Int {
                assertEquals("session", sessionId)
                assertNotNull(supplied.asBinder())
                return CotStreamContractV1.REGISTERED
            }

            override fun send(sessionId: String, message: CotStreamMessageV1, payload: ParcelFileDescriptor): CotStreamResultV1 {
                assertEquals("session", sessionId)
                assertTrue(valid(message, false))
                assertArrayEquals(digest, message.digest)
                payload.close()
                return CotStreamResultV1(CotStreamContractV1.LOCAL_PROCESSED, message.messageId)
            }
        }
        fun remote(target: IBinder) = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, transactionFlags: Int): Boolean {
                flags.add(transactionFlags)
                return target.transact(code, data, reply, transactionFlags)
            }
        }
        try {
            val hostProxy = ICotStreamHostV1.Stub.asInterface(remote(host))
            val endpointProxy = ICotStreamEndpointV1.Stub.asInterface(remote(endpoint))
            assertEquals(CotStreamContractV1.REGISTERED, hostProxy.register("session", endpoint))
            val hostResult = hostProxy.send(
                "session",
                message().copy(origin = CotStreamContractV1.PLUGIN_REMOTE, peer = "peer", deadlineEpochMillis = null),
                descriptors[0],
            )
            val pluginResult = endpointProxy.send("session", message(), descriptors[0])
            assertEquals(CotStreamResultV1(CotStreamContractV1.LOCAL_PROCESSED, "message"), hostResult)
            assertEquals(CotStreamResultV1(CotStreamContractV1.ADMITTED_VOLATILE, "message"), pluginResult)
            assertEquals(listOf(0, 0, 0), flags)
            assertTransaction(ICotStreamHostV1.Stub::class.java, "register", 0)
            assertTransaction(ICotStreamHostV1.Stub::class.java, "send", 1)
            assertTransaction(ICotStreamEndpointV1.Stub::class.java, "send", 0)
        } finally {
            descriptors.forEach { it.close() }
        }
    }

    private fun message() = CotStreamMessageV1(
        messageId = "message",
        channelId = "channel",
        origin = CotStreamContractV1.HOST_LOCAL,
        category = CotStreamContractV1.PLI,
        payloadKind = CotStreamContractV1.COT_XML_UTF8,
        senderUid = "sender",
        recipientUid = null,
        senderCallsign = null,
        workspaceId = null,
        externalId = null,
        sentAtEpochMillis = null,
        deadlineEpochMillis = 1000L,
        peer = null,
        source = null,
        payloadLength = 1,
        digest = digest.copyOf(),
    )

    private fun valid(message: CotStreamMessageV1, hostToPlugin: Boolean) =
        CotStreamContractV1.isValidMessage(message, hostToPlugin)

    private fun assertTransaction(stub: Class<*>, name: String, offset: Int) {
        val field = stub.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
