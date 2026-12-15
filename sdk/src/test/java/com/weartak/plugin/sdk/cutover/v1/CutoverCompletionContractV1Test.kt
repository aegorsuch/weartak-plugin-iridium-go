package com.weartak.plugin.sdk.cutover.v1

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CutoverCompletionContractV1Test {
    private val id = "0123456789abcdef0123456789abcdef"

    @Test
    fun readRequiresExactTypedShapeAndOpaqueId() {
        val valid = result()
        assertTrue(CutoverCompletionContractV1.isValidReadResult(valid))
        assertTrue(check(valid) { putInt("phase", CutoverCompletionContractV1.COMPLETED) })
        assertFalse(check(valid) { putString("extra", "value") })
        assertFalse(check(valid) { remove("phase") })
        assertFalse(check(valid) { putLong("phase", 1) })
        assertFalse(check(valid) { putInt("phase", 3) })
        assertFalse(check(valid) { putString("cutoverId", id.uppercase()) })
        assertFalse(check(valid) { putString("cutoverId", id.dropLast(1)) })
        assertFalse(check(valid) { putString("cutoverId", "g".repeat(32)) })
        assertFalse(check(valid) { putInt("code", 8) })
        val failure = Bundle().apply { putInt("code", CutoverCompletionContractV1.RECOVERY_REQUIRED) }
        assertTrue(CutoverCompletionContractV1.isValidReadResult(failure))
        failure.putString("cutoverId", id)
        assertFalse(CutoverCompletionContractV1.isValidReadResult(failure))
    }

    @Test
    fun proxyPreservesSynchronousTransactionsAndResults() {
        val observed = mutableListOf<Int>()
        val service = object : ICutoverCompletionV1.Stub() {
            override fun readCutover(sessionId: String): Bundle {
                assertEquals("session", sessionId)
                return result()
            }

            override fun commitCutover(sessionId: String, cutoverId: String): Int {
                assertEquals("session", sessionId)
                assertEquals(id, cutoverId)
                return CutoverCompletionContractV1.UNCERTAIN
            }
        }
        val proxy = ICutoverCompletionV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                observed.add(flags)
                return service.transact(code, data, reply, flags)
            }
        })
        assertTrue(CutoverCompletionContractV1.isValidReadResult(proxy.readCutover("session")))
        assertEquals(CutoverCompletionContractV1.UNCERTAIN, proxy.commitCutover("session", id))
        assertEquals(listOf(0, 0), observed)
        assertTransaction("readCutover", 0)
        assertTransaction("commitCutover", 1)
    }

    private fun result() = Bundle().apply {
        putInt("code", CutoverCompletionContractV1.OK)
        putInt("phase", CutoverCompletionContractV1.PREPARED)
        putString("cutoverId", id)
    }

    private fun check(original: Bundle, edit: Bundle.() -> Unit) =
        CutoverCompletionContractV1.isValidReadResult(Bundle(original).apply(edit))

    private fun assertTransaction(name: String, offset: Int) {
        val field = ICutoverCompletionV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
