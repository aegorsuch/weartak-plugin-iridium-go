package com.weartak.plugin.sdk.dittoruntime

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.weartak.plugin.sdk.ditto.v1.DittoLeaseResultV1
import com.weartak.plugin.sdk.ditto.v1.DittoStatusV1
import com.weartak.plugin.sdk.ditto.v1.IDittoDiscoveryV1
import com.weartak.plugin.sdk.ditto.v1.IDittoHostControlV1
import com.weartak.plugin.sdk.ditto.v1.IDittoOwnershipV1
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DittoOwnershipCompatibilityTest {
    @Test
    fun legacyStructuredParcelLayoutsReadAndWriteBothDirections() {
        val parcel = Parcel.obtain()
        try {
            parcel.writeInt(12)
            parcel.writeInt(1)
            parcel.writeInt(1)
            parcel.setDataPosition(0)
            val status = DittoStatusV1.CREATOR.createFromParcel(parcel)
            assertEquals(1, status.protocolVersion)
            assertEquals(1, status.availability)
            parcel.setDataPosition(0)
            status.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            assertEquals(12, parcel.readInt())
            assertEquals(1, parcel.readInt())
            assertEquals(1, parcel.readInt())

            parcel.setDataPosition(0)
            parcel.writeInt(16)
            parcel.writeInt(1)
            parcel.writeLong(1234567890123L)
            parcel.setDataPosition(0)
            val lease = DittoLeaseResultV1.CREATOR.createFromParcel(parcel)
            assertEquals(1, lease.status)
            assertEquals(1234567890123L, lease.generation)
            parcel.setDataPosition(0)
            lease.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            assertEquals(16, parcel.readInt())
            assertEquals(1, parcel.readInt())
            assertEquals(1234567890123L, parcel.readLong())
        } finally {
            parcel.recycle()
        }
    }

    @Test
    fun ownershipAndDiscoveryWireTransactionsRemainCompatible() {
        val session = Binder()
        val host = object : IDittoHostControlV1.Stub() {
            override fun quiesceBundledEngine() = true
        }
        val ownership = object : IDittoOwnershipV1.Stub() {
            override fun acquire(actualSession: IBinder, actualHost: IDittoHostControlV1): DittoLeaseResultV1 {
                assertSame(session, actualSession)
                assertTrue(actualHost.quiesceBundledEngine())
                return DittoLeaseResultV1().apply { status = 1; generation = 42L }
            }
            override fun release(actualSession: IBinder, generation: Long): DittoLeaseResultV1 {
                assertSame(session, actualSession)
                assertEquals(42L, generation)
                return DittoLeaseResultV1().apply { status = 3; this.generation = generation }
            }
        }
        val discovery = object : IDittoDiscoveryV1.Stub() {
            override fun getStatus() = DittoStatusV1().apply { protocolVersion = 1; availability = 1 }
            override fun getOwnership(): IDittoOwnershipV1 = IDittoOwnershipV1.Stub.asInterface(remote(ownership))
        }
        val proxy = IDittoDiscoveryV1.Stub.asInterface(remote(discovery))
        assertEquals(1, proxy.status.protocolVersion)
        assertEquals(1, proxy.status.availability)
        val remoteOwnership = proxy.ownership!!
        assertEquals(42L, remoteOwnership.acquire(session, IDittoHostControlV1.Stub.asInterface(remote(host))).generation)
        assertEquals(3, remoteOwnership.release(session, 42L).status)

        assertTransactions(IDittoDiscoveryV1.Stub::class.java, "getStatus", "getOwnership")
        assertTransactions(IDittoOwnershipV1.Stub::class.java, "acquire", "release")
        assertTransactions(IDittoHostControlV1.Stub::class.java, "quiesceBundledEngine")
    }

    private fun assertTransactions(stub: Class<*>, vararg methods: String) {
        methods.forEachIndexed { index, name ->
            val field = stub.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
    }

    private fun remote(target: Binder): IBinder = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
            target.transact(code, data, reply, flags)
    }
}
