package com.weartak.plugin.sdk.dittolifetime.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.weartak.plugin.sdk.aidl.IWearTakPlugin
import com.weartak.plugin.sdk.community.v1.CommunityIdentityContract
import com.weartak.plugin.sdk.community.v1.ICommunityIdentityControlV1
import com.weartak.plugin.sdk.ditto.v1.IDittoDiscoveryV1
import com.weartak.plugin.sdk.ditto.v1.IDittoOwnershipV1
import com.weartak.plugin.sdk.dittodrain.v1.IDittoDrainV1
import com.weartak.plugin.sdk.dittoruntime.aidl.IDittoRuntimeV1
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DittoLifetimeContractV1Test {
    @Test
    fun incarnationIdRequiresExactLowercaseHex() {
        assertTrue(DittoLifetimeContractV1.isValidIncarnationId("0123456789abcdef0123456789abcdef"))
        assertFalse(DittoLifetimeContractV1.isValidIncarnationId(null))
        assertFalse(DittoLifetimeContractV1.isValidIncarnationId("0123456789abcdef0123456789abcde"))
        assertFalse(DittoLifetimeContractV1.isValidIncarnationId("0123456789abcdef0123456789abcdef0"))
        assertFalse(DittoLifetimeContractV1.isValidIncarnationId("0123456789ABCDEF0123456789abcdef"))
        assertFalse(DittoLifetimeContractV1.isValidIncarnationId("0123456789abcdef0123456789abcdeg"))
    }

    @Test
    fun proxiesCarryExactLeaseIncarnationAndLifetime() {
        val session = Binder()
        val lifetime = Binder()
        val id = "0123456789abcdef0123456789abcdef"
        val flags = mutableListOf<Int>()
        val witness = object : IDittoHostWitnessV1.Stub() {
            override fun register(actual: IBinder, generation: Long, incarnationId: String, binder: IBinder): Int {
                assertSame(session, actual)
                assertEquals(7L, generation)
                assertEquals(id, incarnationId)
                assertSame(lifetime, binder)
                return DittoLifetimeContractV1.GRANTED
            }

            override fun getGrantStatus(actual: IBinder, generation: Long, incarnationId: String, binder: IBinder): Int {
                assertSame(session, actual)
                assertEquals(7L, generation)
                assertEquals(id, incarnationId)
                assertSame(lifetime, binder)
                return DittoLifetimeContractV1.UNCERTAIN
            }
        }
        val witnessProxy = IDittoHostWitnessV1.Stub.asInterface(remote(witness, flags))
        val service = object : IDittoIncarnationV1.Stub() {
            override fun getVersion(): Int = DittoLifetimeContractV1.VERSION

            override fun prepare(actual: IBinder, generation: Long, incarnationId: String, host: IDittoHostWitnessV1): Int {
                assertSame(session, actual)
                assertEquals(7L, generation)
                assertEquals(id, incarnationId)
                assertEquals(witnessProxy.asBinder(), host.asBinder())
                return DittoLifetimeContractV1.PENDING
            }
        }
        val proxy = IDittoIncarnationV1.Stub.asInterface(remote(service, flags))
        assertEquals(DittoLifetimeContractV1.VERSION, proxy.getVersion())
        assertEquals(DittoLifetimeContractV1.PENDING, proxy.prepare(session, 7L, id, witnessProxy))
        assertEquals(DittoLifetimeContractV1.GRANTED, witnessProxy.register(session, 7L, id, lifetime))
        assertEquals(DittoLifetimeContractV1.UNCERTAIN, witnessProxy.getGrantStatus(session, 7L, id, lifetime))
        assertEquals(listOf(0, 0, 0, 0), flags)
    }

    @Test
    fun separateDescriptorsAndTransactionOrderPreserveLegacyInterfaces() {
        val descriptors = setOf(
            IWearTakPlugin.Stub.DESCRIPTOR,
            IDittoRuntimeV1.Stub.DESCRIPTOR,
            IDittoDiscoveryV1.Stub.DESCRIPTOR,
            IDittoOwnershipV1.Stub.DESCRIPTOR,
            ICommunityIdentityControlV1.Stub.DESCRIPTOR,
            IDittoDrainV1.Stub.DESCRIPTOR,
            IDittoIncarnationV1.Stub.DESCRIPTOR,
            IDittoHostWitnessV1.Stub.DESCRIPTOR,
        )
        assertEquals(8, descriptors.size)
        assertTransactions(IDittoDiscoveryV1.Stub::class.java, listOf("getStatus", "getOwnership"))
        assertTransactions(IDittoOwnershipV1.Stub::class.java, listOf("acquire", "release"))
        assertTransactions(ICommunityIdentityControlV1.Stub::class.java, listOf("getVersion", "readCommunityIdentity"))
        assertTransactions(IDittoIncarnationV1.Stub::class.java, listOf("getVersion", "prepare"))
        assertTransactions(IDittoHostWitnessV1.Stub::class.java, listOf("register", "getGrantStatus"))
        assertEquals("com.weartak.plugin.ditto.community.version", CommunityIdentityContract.EXTRA_VERSION)
        assertEquals("com.weartak.plugin.ditto.community.v1", CommunityIdentityContract.EXTRA_CONTROL)
        val legacy = Binder().apply { attachInterface(null, IWearTakPlugin.Stub.DESCRIPTOR) }
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IDittoIncarnationV1.Stub.DESCRIPTOR)
            assertFalse(legacy.transact(IBinder.FIRST_CALL_TRANSACTION, data, reply, 0))
        } finally {
            data.recycle()
            reply.recycle()
        }
        assertFalse(DittoLifetimeContractV1.isKnownResult(-1))
        assertFalse(DittoLifetimeContractV1.isKnownResult(DittoLifetimeContractV1.REVOKED + 1))
    }

    private fun assertTransactions(stub: Class<*>, names: List<String>) {
        names.forEachIndexed { index, name ->
            val field = stub.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
    }

    private fun remote(target: Binder, flags: MutableList<Int>): IBinder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, transactionFlags: Int): Boolean {
            flags += transactionFlags
            return target.transact(code, data, reply, transactionFlags)
        }
    }
}
