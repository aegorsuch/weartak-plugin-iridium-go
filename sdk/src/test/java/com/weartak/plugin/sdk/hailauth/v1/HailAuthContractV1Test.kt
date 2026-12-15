package com.weartak.plugin.sdk.hailauth.v1

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HailAuthContractV1Test {
    private val nonce = ByteArray(16) { it.toByte() }

    private fun state() = HailAuthStateV1(
        HailAuthContractV1.VERSION, nonce, 2, 1, HailAuthContractV1.POLICY_ENABLED,
        HailAuthContractV1.POLICY_ENABLED, HailAuthContractV1.LOCAL_ENABLED,
        HailAuthContractV1.READY_ALL, HailAuthContractV1.BARRIER_DRAINED,
    )

    @Test
    fun stateAndResultRejectMalformedOrUncorrelatedValues() {
        val s = state()
        assertTrue(HailAuthContractV1.isValidResult(HailAuthResultV1(HailAuthContractV1.OK, s)))
        assertTrue(HailAuthContractV1.matchesTuple(s, nonce.copyOf(), 2, 1))
        assertFalse(HailAuthContractV1.matchesTuple(s, ByteArray(16), 2, 1))
        assertFalse(HailAuthContractV1.matchesTuple(s, nonce, 3, 1))
        assertFalse(HailAuthContractV1.matchesTuple(s, nonce, 2, 2))
        assertFalse(HailAuthContractV1.isValidState(s.copy(nonce = ByteArray(15))))
        assertFalse(HailAuthContractV1.isValidState(s.copy(pluginGeneration = 0)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(coreGeneration = -1)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(managedPolicy = 5)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(corePolicy = -1)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(localChoice = 3)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(readiness = 16)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(barrier = 2)))
        assertFalse(HailAuthContractV1.isValidState(s.copy(coreGeneration = 0)))
        val bootstrap = s.copy(
            coreGeneration = 0, corePolicy = HailAuthContractV1.POLICY_UNAVAILABLE,
            barrier = HailAuthContractV1.BARRIER_PENDING,
        )
        assertTrue(HailAuthContractV1.isValidState(bootstrap))
        assertFalse(HailAuthContractV1.isValidState(bootstrap.copy(barrier = HailAuthContractV1.BARRIER_DRAINED)))
        assertTrue(HailAuthContractV1.isValidResult(HailAuthResultV1(HailAuthContractV1.PENDING, bootstrap)))
        assertFalse(HailAuthContractV1.isValidResult(HailAuthResultV1(HailAuthContractV1.PENDING, s)))
        assertFalse(HailAuthContractV1.isValidResult(HailAuthResultV1(HailAuthContractV1.OK, null)))
        assertTrue(HailAuthContractV1.isValidResult(HailAuthResultV1(HailAuthContractV1.STALE, null)))
        assertFalse(HailAuthContractV1.isValidResult(HailAuthResultV1(HailAuthContractV1.STALE, s)))
        assertFalse(HailAuthContractV1.isValidResult(HailAuthResultV1(9, null)))
    }

    @Test
    fun binderProxiesPreserveSynchronousCallsAndTransactionOrder() {
        val flags = mutableListOf<Int>()
        val host = object : IHailAuthHostV1.Stub() {
            override fun invalidate(received: ByteArray, pluginGeneration: Long): Int {
                assertArrayEquals(nonce, received)
                assertEquals(2L, pluginGeneration)
                return HailAuthContractV1.OK
            }
        }
        val plugin = object : IHailAuthPluginV1.Stub() {
            override fun read(received: ByteArray): HailAuthResultV1 {
                assertArrayEquals(nonce, received)
                return HailAuthResultV1(HailAuthContractV1.OK, state())
            }
            override fun reportCorePolicy(received: ByteArray, coreGeneration: Long, policy: Int): HailAuthResultV1 {
                assertArrayEquals(nonce, received)
                assertEquals(1L, coreGeneration)
                assertEquals(HailAuthContractV1.POLICY_ENABLED, policy)
                return HailAuthResultV1(HailAuthContractV1.STALE, null)
            }
            override fun ackHostDrain(received: ByteArray, pluginGeneration: Long, coreGeneration: Long): HailAuthResultV1 {
                assertArrayEquals(nonce, received)
                assertEquals(2L, pluginGeneration)
                assertEquals(1L, coreGeneration)
                return HailAuthResultV1(HailAuthContractV1.OK, state())
            }
            override fun readBarrier(received: ByteArray, pluginGeneration: Long, coreGeneration: Long): HailAuthResultV1 {
                assertArrayEquals(nonce, received)
                assertEquals(2L, pluginGeneration)
                assertEquals(1L, coreGeneration)
                return HailAuthResultV1(HailAuthContractV1.OK, state())
            }
        }
        fun remote(target: IBinder) = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, transactionFlags: Int): Boolean {
                flags.add(transactionFlags)
                return target.transact(code, data, reply, transactionFlags)
            }
        }
        val hostProxy = IHailAuthHostV1.Stub.asInterface(remote(host))
        val pluginProxy = IHailAuthPluginV1.Stub.asInterface(remote(plugin))
        assertEquals(HailAuthContractV1.OK, hostProxy.invalidate(nonce, 2))
        val returned = pluginProxy.read(nonce)
        assertTrue(HailAuthContractV1.isValidResult(returned))
        assertTrue(HailAuthContractV1.matchesTuple(returned.state, nonce, 2, 1))
        assertEquals(HailAuthContractV1.STALE, pluginProxy.reportCorePolicy(nonce, 1, HailAuthContractV1.POLICY_ENABLED).code)
        assertTrue(HailAuthContractV1.isValidResult(pluginProxy.ackHostDrain(nonce, 2, 1)))
        assertTrue(HailAuthContractV1.isValidResult(pluginProxy.readBarrier(nonce, 2, 1)))
        assertEquals(listOf(0, 0, 0, 0, 0), flags)
        assertTransaction(IHailAuthHostV1.Stub::class.java, "invalidate", 0)
        listOf("read", "reportCorePolicy", "ackHostDrain", "readBarrier").forEachIndexed { index, name ->
            assertTransaction(IHailAuthPluginV1.Stub::class.java, name, index)
        }
    }

    private fun assertTransaction(stub: Class<*>, name: String, offset: Int) {
        val field = stub.getDeclaredField("TRANSACTION_$name")
        field.isAccessible = true
        assertEquals(IBinder.FIRST_CALL_TRANSACTION + offset, field.getInt(null))
    }
}
