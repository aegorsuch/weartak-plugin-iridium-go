package com.weartak.plugin.sdk.pli.v1

import android.os.Bundle
import android.os.IBinder
import com.weartak.plugin.sdk.aidl.IWearTakPlugin
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PliDetailContractV1Test {
    @Test
    fun snapshotRoundTripAndWrongTypes() {
        val snapshot = PliSnapshotV1("request", 100L, "uid", "call", 90L, true, 80, 98.6f, 35, 75)
        assertEquals(snapshot, PliSnapshotV1.fromBundle(snapshot.toBundle()))
        val optionalAbsent = snapshot.copy(heartRateBpm = null, skinTemperatureF = null, ageYears = null, weightKg = null)
        assertEquals(optionalAbsent, PliSnapshotV1.fromBundle(optionalAbsent.toBundle()))
        assertNull(PliSnapshotV1.fromBundle(snapshot.toBundle().apply { putLong("heartRateBpm", 80L) }))
        assertNull(PliSnapshotV1.fromBundle(snapshot.toBundle().apply { remove("activeManualEmergency") }))
        assertNull(PliSnapshotV1.fromBundle(optionalAbsent.toBundle().apply { putString("ageYears", null) }))
        assertEquals(snapshot.copy(managedHailEnabled = true),
            PliSnapshotV1.fromBundle(snapshot.copy(managedHailEnabled = true).toBundle()))
        assertEquals(snapshot.copy(managedHailEnabled = false),
            PliSnapshotV1.fromBundle(snapshot.copy(managedHailEnabled = false).toBundle()))
        assertNull(PliSnapshotV1.fromBundle(snapshot.toBundle().apply { putString("managedHailEnabled", "true") }))
    }

    @Test
    fun resultContainsStructuredDataOnlyForOk() {
        val result = PliDetailContractV1.providerResult(
            PliDetailContractV1.OK, listOf(PliDetailV1("detail", mapOf("name" to "a&b"), "<text>")),
        )
        assertEquals(0, result.getInt("status"))
        val detail = result.getParcelableArrayList<Bundle>("details")!!.single()
        assertEquals("detail", detail.getString("tag"))
        assertEquals("a&b", detail.getBundle("attributes")!!.getString("name"))
        assertEquals("<text>", detail.getString("text"))
        val disabled = PliDetailContractV1.providerResult(PliDetailContractV1.DISABLED)
        assertFalse(disabled.containsKey("details"))
        assertThrows(IllegalArgumentException::class.java) {
            PliDetailContractV1.providerResult(PliDetailContractV1.ERROR, listOf(PliDetailV1("x", emptyMap())))
        }
        assertThrows(IllegalArgumentException::class.java) { PliDetailContractV1.providerResult(4) }
    }

    @Test
    fun hostVersionNegotiationUsesOnlyVersionExtra() {
        assertTrue(PliDetailContractV1.hostSupportsPliDetails(Bundle().apply {
            putInt(PliDetailContractV1.EXTRA_VERSION, PliDetailContractV1.VERSION)
        }))
        assertFalse(PliDetailContractV1.hostSupportsPliDetails(Bundle().apply {
            putInt(PliDetailContractV1.EXTRA_VERSION, PliDetailContractV1.VERSION + 1)
        }))
        assertFalse(PliDetailContractV1.hostSupportsPliDetails(Bundle().apply {
            putString(PliDetailContractV1.EXTRA_VERSION, "1")
        }))
        assertFalse(PliDetailContractV1.hostSupportsPliDetails(Bundle()))
        assertNotNull(IWearTakPlugin::class.java.getMethod("buildPliDetails", Bundle::class.java))
    }
}
