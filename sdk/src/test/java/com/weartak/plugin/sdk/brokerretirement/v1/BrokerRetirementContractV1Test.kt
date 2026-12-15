package com.weartak.plugin.sdk.brokerretirement.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BrokerRetirementContractV1Test {
    @Test
    fun proxyPreservesSynchronousRetirementAndUncertainResult() {
        val service = object : IBrokerRetirementV1.Stub() {
            override fun retire(sessionId: String): Int {
                assertEquals("session", sessionId)
                return BrokerRetirementContractV1.UNCERTAIN
            }
        }
        var observedFlags = -1
        val proxy = IBrokerRetirementV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                observedFlags = flags
                return service.transact(code, data, reply, flags)
            }
        })

        assertEquals(BrokerRetirementContractV1.UNCERTAIN, proxy.retire("session"))
        assertEquals(0, observedFlags)
        val transaction = IBrokerRetirementV1.Stub::class.java.getDeclaredField("TRANSACTION_retire")
        transaction.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION, transaction.getInt(null))
    }
}
