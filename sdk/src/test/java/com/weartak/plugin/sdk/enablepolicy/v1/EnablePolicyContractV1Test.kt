package com.weartak.plugin.sdk.enablepolicy.v1

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EnablePolicyContractV1Test {
    @Test
    fun readRequiresExactTypedStateAndKnownOutcomes() {
        val state = result()
        assertTrue(valid(state))
        assertTrue(check(state) { putInt("application", EnablePolicyContractV1.FAILED) })
        assertFalse(check(state) { putInt("revision", 1) })
        assertFalse(check(state) { putLong("revision", 0) })
        assertFalse(check(state) { putInt("desiredEnabled", 1) })
        assertFalse(check(state) { remove("localEnableBlocked") })
        assertFalse(check(state) { putInt("menuNavigationBlocked", 0) })
        assertFalse(check(state) { putInt("application", 4) })
        assertFalse(check(state) { putString("extra", "value") })
        assertFalse(check(state) { putInt("code", 8) })
        val failure = Bundle().apply { putInt("code", EnablePolicyContractV1.UNAVAILABLE) }
        assertTrue(valid(failure))
        failure.putLong("revision", 1)
        assertFalse(valid(failure))
    }

    @Test
    fun binderProxiesPreserveArgumentsCodesAndTransactionOrder() {
        val flags = mutableListOf<Int>()
        val listener = object : IEnablePolicyListenerV1.Stub() {
            override fun onPolicyChanged(sessionId: String, revision: Long) {
                assertEquals("session", sessionId)
                assertEquals(2L, revision)
            }
        }
        val host = object : IEnablePolicyHostV1.Stub() {
            override fun register(sessionId: String, callback: IEnablePolicyListenerV1): Int {
                assertEquals("session", sessionId)
                assertEquals(listener.asBinder(), callback.asBinder())
                return EnablePolicyContractV1.OK
            }

            override fun read(sessionId: String): Bundle {
                assertEquals("session", sessionId)
                return result()
            }

            override fun requestEnabled(sessionId: String, expectedRevision: Long, enabled: Boolean): Int {
                assertEquals("session", sessionId)
                assertEquals(1L, expectedRevision)
                assertTrue(enabled)
                return EnablePolicyContractV1.REQUEST_ACCEPTED_PENDING
            }

            override fun reportApplied(sessionId: String, revision: Long, application: Int): Int {
                assertEquals("session", sessionId)
                assertEquals(1L, revision)
                assertEquals(EnablePolicyContractV1.APPLIED, application)
                return EnablePolicyContractV1.STALE
            }
        }
        fun remote(target: IBinder) = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, transactionFlags: Int): Boolean {
                flags.add(transactionFlags)
                return target.transact(code, data, reply, transactionFlags)
            }
        }
        val hostProxy = IEnablePolicyHostV1.Stub.asInterface(remote(host))
        val listenerProxy = IEnablePolicyListenerV1.Stub.asInterface(remote(listener))
        assertEquals(EnablePolicyContractV1.OK, hostProxy.register("session", listener))
        assertTrue(valid(hostProxy.read("session")))
        assertEquals(EnablePolicyContractV1.REQUEST_ACCEPTED_PENDING, hostProxy.requestEnabled("session", 1L, true))
        assertEquals(EnablePolicyContractV1.STALE, hostProxy.reportApplied("session", 1L, EnablePolicyContractV1.APPLIED))
        listenerProxy.onPolicyChanged("session", 2L)
        assertEquals(listOf(0, 0, 0, 0, IBinder.FLAG_ONEWAY), flags)
        assertTransaction(IEnablePolicyHostV1.Stub::class.java, "register", 0)
        assertTransaction(IEnablePolicyHostV1.Stub::class.java, "read", 1)
        assertTransaction(IEnablePolicyHostV1.Stub::class.java, "requestEnabled", 2)
        assertTransaction(IEnablePolicyHostV1.Stub::class.java, "reportApplied", 3)
        assertTransaction(IEnablePolicyListenerV1.Stub::class.java, "onPolicyChanged", 0)
    }

    private fun result() = Bundle().apply {
        putInt("code", EnablePolicyContractV1.OK)
        putLong("revision", 1)
        putBoolean("desiredEnabled", false)
        putBoolean("localEnableBlocked", false)
        putBoolean("menuNavigationBlocked", true)
        putInt("application", EnablePolicyContractV1.PENDING)
    }

    private fun valid(value: Bundle) = EnablePolicyContractV1.isValidReadResult(value)
    private fun check(original: Bundle, edit: Bundle.() -> Unit) = valid(Bundle(original).apply(edit))
    private fun assertTransaction(stub: Class<*>, name: String, offset: Int) {
        val field = stub.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
