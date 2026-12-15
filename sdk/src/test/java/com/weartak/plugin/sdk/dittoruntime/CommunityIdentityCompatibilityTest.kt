package com.weartak.plugin.sdk.dittoruntime

import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import com.weartak.plugin.sdk.community.v1.CommunityIdentityContract
import com.weartak.plugin.sdk.community.v1.ICommunityIdentityControlV1
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommunityIdentityCompatibilityTest {
    @Test
    fun proxyPreservesLegacyTransactionsAndFailureBundle() {
        val service = object : ICommunityIdentityControlV1.Stub() {
            override fun getVersion() = CommunityIdentityContract.VERSION
            override fun readCommunityIdentity() = Bundle().apply {
                putString(CommunityIdentityContract.KEY_STATUS, CommunityIdentityContract.INACTIVE)
            }
        }
        val proxy = ICommunityIdentityControlV1.Stub.asInterface(object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean =
                service.transact(code, data, reply, flags)
        })
        assertEquals(1, proxy.version)
        val result = proxy.readCommunityIdentity()
        assertEquals(CommunityIdentityContract.INACTIVE, result.getString(CommunityIdentityContract.KEY_STATUS))
        assertNull(result.getString(CommunityIdentityContract.KEY_IDENTITY))
        listOf("getVersion", "readCommunityIdentity").forEachIndexed { index, name ->
            val field = ICommunityIdentityControlV1.Stub::class.java.getDeclaredField("TRANSACTION_$name")
            field.isAccessible = true
            assertEquals(IBinder.FIRST_CALL_TRANSACTION + index, field.getInt(null))
        }
    }
}
