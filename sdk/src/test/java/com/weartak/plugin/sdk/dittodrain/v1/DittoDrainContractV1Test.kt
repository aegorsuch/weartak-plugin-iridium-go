package com.weartak.plugin.sdk.dittodrain.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.weartak.plugin.sdk.aidl.IWearTakPlugin
import com.weartak.plugin.sdk.dittoruntime.aidl.IDittoRuntimeV1
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DittoDrainContractV1Test {
    @Test
    fun operationIdsRequireExactLowercaseHexShape() {
        assertTrue(DittoDrainContractV1.isValidOperationId("0123456789abcdef0123456789abcdef"))
        assertFalse(DittoDrainContractV1.isValidOperationId(null))
        assertFalse(DittoDrainContractV1.isValidOperationId("0123456789abcdef0123456789abcde"))
        assertFalse(DittoDrainContractV1.isValidOperationId("0123456789abcdef0123456789abcdef0"))
        assertFalse(DittoDrainContractV1.isValidOperationId("0123456789ABCDEF0123456789abcdef"))
        assertFalse(DittoDrainContractV1.isValidOperationId("0123456789abcdef0123456789abcdeg"))
    }

    @Test
    fun proxyCarriesExactLeaseAndOperationWithSynchronousResults() {
        val session = Binder()
        val operationId = "0123456789abcdef0123456789abcdef"
        val calls = mutableListOf<String>()
        val service = object : IDittoDrainV1.Stub() {
            override fun getVersion(actual: IBinder, generation: Long): Int {
                assertSame(session, actual)
                assertEquals(7L, generation)
                calls += "version"
                return DittoDrainContractV1.VERSION
            }

            override fun beginDrain(actual: IBinder, generation: Long, id: String): Int {
                assertSame(session, actual)
                assertEquals(7L, generation)
                assertEquals(operationId, id)
                calls += "begin"
                return DittoDrainContractV1.PENDING
            }

            override fun getDrainStatus(actual: IBinder, generation: Long, id: String): Int {
                assertSame(session, actual)
                assertEquals(7L, generation)
                assertEquals(operationId, id)
                calls += "status"
                return DittoDrainContractV1.UNCERTAIN
            }
        }
        val flags = mutableListOf<Int>()
        val proxy = IDittoDrainV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, transactionFlags: Int): Boolean {
                flags += transactionFlags
                return service.transact(code, data, reply, transactionFlags)
            }
        })

        assertEquals(DittoDrainContractV1.VERSION, proxy.getVersion(session, 7L))
        assertEquals(DittoDrainContractV1.PENDING, proxy.beginDrain(session, 7L, operationId))
        assertEquals(DittoDrainContractV1.UNCERTAIN, proxy.getDrainStatus(session, 7L, operationId))
        assertEquals(listOf("version", "begin", "status"), calls)
        assertEquals(listOf(0, 0, 0), flags)
    }

    @Test
    fun drainHasSeparateDescriptorAndStableTransactionOrder() {
        assertNotEquals(IWearTakPlugin.Stub.DESCRIPTOR, IDittoDrainV1.Stub.DESCRIPTOR)
        assertNotEquals(IDittoRuntimeV1.Stub.DESCRIPTOR, IDittoDrainV1.Stub.DESCRIPTOR)
        listOf("getVersion", "beginDrain", "getDrainStatus").forEachIndexed { index, name ->
            val field = IDittoDrainV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
        assertNull(IDittoDrainV1.Stub.asInterface(null))
        assertTrue(DittoDrainContractV1.isKnownResult(DittoDrainContractV1.DRAINED))
        assertTrue(DittoDrainContractV1.isKnownResult(DittoDrainContractV1.UNCERTAIN))
        assertFalse(DittoDrainContractV1.isKnownResult(-1))
        assertFalse(DittoDrainContractV1.isKnownResult(DittoDrainContractV1.UNAVAILABLE + 1))
    }
}
