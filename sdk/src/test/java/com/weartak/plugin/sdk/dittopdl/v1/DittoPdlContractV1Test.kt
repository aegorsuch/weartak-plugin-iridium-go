package com.weartak.plugin.sdk.dittopdl.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DittoPdlContractV1Test {
    @Test
    fun boundsRejectInvalidOperationIdsAndOversizeIdentity() {
        assertTrue(DittoPdlContractV1.isValidOperationId("x".repeat(128)))
        assertFalse(DittoPdlContractV1.isValidOperationId("x".repeat(129)))
        assertFalse(DittoPdlContractV1.isValidOperationId("x\n"))
        assertFalse(DittoPdlContractV1.isValidOperationId("\uD800"))
        assertFalse(DittoPdlContractV1.isValidOperationId("é".repeat(65)))
        assertTrue(DittoPdlContractV1.isValidIdentitySize("x".repeat(16_384)))
        assertFalse(DittoPdlContractV1.isValidIdentitySize("x".repeat(16_385)))
        assertFalse(DittoPdlContractV1.isValidIdentitySize(""))
        assertFalse(DittoPdlContractV1.isValidIdentitySize(null))
    }

    @Test
    fun proxyCarriesSessionAndCorrelatedStatus() {
        val service = RecordingControl()
        val flags = mutableListOf<Int>()
        val proxy = IDittoPdlControlV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flag: Int): Boolean {
                flags.add(flag)
                return service.transact(code, data, reply, flag)
            }
        })
        val session = Binder()
        assertEquals(DittoPdlSessionResultV1.OK, proxy.openSession(session))
        assertEquals(DittoPdlContractV1.VERSION, proxy.getVersion(session))
        assertEquals(DittoPdlApplyResultV1.ACCEPTED_PENDING, proxy.applyCustomPdl(session, "op1", "identity"))
        assertEquals(DittoPdlStatusV1.PENDING, proxy.getApplyStatus(session, "op1"))
        assertEquals(DittoPdlApplyResultV1.OPERATION_CONFLICT, proxy.applyCustomPdl(session, "op1", "different"))
        assertEquals(DittoPdlStatusV1.UNKNOWN, proxy.getApplyStatus(session, "other"))
        assertEquals(DittoPdlSessionResultV1.BUSY, proxy.closeSession(session))
        service.status = DittoPdlStatusV1.SAVED_PENDING_ACTIVATION
        assertEquals(DittoPdlStatusV1.SAVED_PENDING_ACTIVATION, proxy.getApplyStatus(session, "op1"))
        assertEquals(DittoPdlSessionResultV1.OK, proxy.closeSession(session))
        assertEquals(DittoPdlStatusV1.INACTIVE_SESSION, proxy.getApplyStatus(session, "op1"))
        assertTrue(flags.all { it == 0 })
        listOf("openSession", "closeSession", "getVersion", "applyCustomPdl", "getApplyStatus")
            .forEachIndexed { index, name ->
                val field = IDittoPdlControlV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
                field.isAccessible = true
                assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
            }
    }

    /** Wire-only fake; it does not implement authentication, persistence or runtime fencing. */
    private class RecordingControl : IDittoPdlControlV1.Stub() {
        private var session: IBinder? = null
        private var operationId: String? = null
        var status = DittoPdlStatusV1.UNKNOWN

        override fun openSession(session: IBinder): Int {
            this.session = session
            return DittoPdlSessionResultV1.OK
        }

        override fun closeSession(session: IBinder): Int {
            if (session != this.session) return DittoPdlSessionResultV1.INACTIVE_SESSION
            if (status == DittoPdlStatusV1.PENDING) return DittoPdlSessionResultV1.BUSY
            this.session = null
            return DittoPdlSessionResultV1.OK
        }

        override fun getVersion(session: IBinder): Int =
            if (session == this.session) DittoPdlContractV1.VERSION else DittoPdlContractV1.VERSION_UNAVAILABLE

        override fun applyCustomPdl(session: IBinder, operationId: String, encodedIdentity: String): Int {
            if (session != this.session) return DittoPdlApplyResultV1.INACTIVE_SESSION
            if (this.operationId == operationId) return DittoPdlApplyResultV1.OPERATION_CONFLICT
            if (status == DittoPdlStatusV1.PENDING) return DittoPdlApplyResultV1.BUSY
            this.operationId = operationId
            status = DittoPdlStatusV1.PENDING
            return DittoPdlApplyResultV1.ACCEPTED_PENDING
        }

        override fun getApplyStatus(session: IBinder, operationId: String): Int = when {
            session != this.session -> DittoPdlStatusV1.INACTIVE_SESSION
            operationId != this.operationId -> DittoPdlStatusV1.UNKNOWN
            else -> status
        }
    }
}
