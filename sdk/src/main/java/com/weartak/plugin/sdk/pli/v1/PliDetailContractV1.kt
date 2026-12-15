package com.weartak.plugin.sdk.pli.v1

import android.os.Bundle

/** Optional host-owned PLI detail extension, carried in PluginInitParcel.hostExtras. */
object PliDetailContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.pli.version"

    const val KEY_STATUS = "status"
    const val KEY_DETAILS = "details"
    const val KEY_TAG = "tag"
    const val KEY_ATTRIBUTES = "attributes"
    const val KEY_TEXT = "text"
    const val KEY_REQUEST_ID = "requestId"
    const val KEY_EVENT_TIME_MILLIS = "eventTimeMillis"
    const val KEY_DEVICE_UID = "deviceUid"
    const val KEY_CALLSIGN = "callsign"
    const val KEY_PHYSIO_SAMPLE_TIME_MILLIS = "physioSampleTimeMillis"
    const val KEY_ACTIVE_MANUAL_EMERGENCY = "activeManualEmergency"
    const val KEY_HEART_RATE_BPM = "heartRateBpm"
    const val KEY_SKIN_TEMPERATURE_F = "skinTemperatureF"
    const val KEY_AGE_YEARS = "ageYears"
    const val KEY_WEIGHT_KG = "weightKg"
    const val KEY_MANAGED_HAIL_ENABLED = "managedHailEnabled"

    const val OK = 0
    const val DISABLED = 1
    const val UNLICENSED = 2
    const val ERROR = 3

    /** Host advertises support in PluginInitParcel.hostExtras; no callback Binder is exchanged. */
    fun hostSupportsPliDetails(hostExtras: Bundle): Boolean =
        hostExtras.get(EXTRA_VERSION) == VERSION

    fun providerResult(status: Int, details: List<PliDetailV1> = emptyList()): Bundle {
        require(status in OK..ERROR)
        require(status == OK || details.isEmpty())
        return Bundle().apply {
            putInt(KEY_STATUS, status)
            if (status == OK) {
                putParcelableArrayList(KEY_DETAILS, ArrayList(details.map(PliDetailV1::toBundle)))
            }
        }
    }
}

/** Time is the host's physio snapshot capture time, not each vital's acquisition time. */
data class PliSnapshotV1(
    val requestId: String,
    val eventTimeMillis: Long,
    val deviceUid: String,
    val callsign: String,
    val physioSampleTimeMillis: Long,
    val activeManualEmergency: Boolean,
    val heartRateBpm: Int? = null,
    val skinTemperatureF: Float? = null,
    val ageYears: Int? = null,
    val weightKg: Int? = null,
    val managedHailEnabled: Boolean? = null,
) {
    override fun toString(): String = "PliSnapshotV1([redacted])"

    fun toBundle(): Bundle = Bundle().apply {
        putString(PliDetailContractV1.KEY_REQUEST_ID, requestId)
        putLong(PliDetailContractV1.KEY_EVENT_TIME_MILLIS, eventTimeMillis)
        putString(PliDetailContractV1.KEY_DEVICE_UID, deviceUid)
        putString(PliDetailContractV1.KEY_CALLSIGN, callsign)
        putLong(PliDetailContractV1.KEY_PHYSIO_SAMPLE_TIME_MILLIS, physioSampleTimeMillis)
        putBoolean(PliDetailContractV1.KEY_ACTIVE_MANUAL_EMERGENCY, activeManualEmergency)
        heartRateBpm?.let { putInt(PliDetailContractV1.KEY_HEART_RATE_BPM, it) }
        skinTemperatureF?.let { putFloat(PliDetailContractV1.KEY_SKIN_TEMPERATURE_F, it) }
        ageYears?.let { putInt(PliDetailContractV1.KEY_AGE_YEARS, it) }
        weightKg?.let { putInt(PliDetailContractV1.KEY_WEIGHT_KG, it) }
        managedHailEnabled?.let { putBoolean(PliDetailContractV1.KEY_MANAGED_HAIL_ENABLED, it) }
    }

    companion object {
        /** Rejects missing or incorrectly typed fields, including explicitly null optional values. */
        fun fromBundle(bundle: Bundle): PliSnapshotV1? {
            val requestId = bundle.get(PliDetailContractV1.KEY_REQUEST_ID) as? String ?: return null
            val eventTime = bundle.get(PliDetailContractV1.KEY_EVENT_TIME_MILLIS) as? Long ?: return null
            val deviceUid = bundle.get(PliDetailContractV1.KEY_DEVICE_UID) as? String ?: return null
            val callsign = bundle.get(PliDetailContractV1.KEY_CALLSIGN) as? String ?: return null
            val physioTime = bundle.get(PliDetailContractV1.KEY_PHYSIO_SAMPLE_TIME_MILLIS) as? Long ?: return null
            val emergency = bundle.get(PliDetailContractV1.KEY_ACTIVE_MANUAL_EMERGENCY) as? Boolean ?: return null
            val hr = bundle.get(PliDetailContractV1.KEY_HEART_RATE_BPM)
            val temperature = bundle.get(PliDetailContractV1.KEY_SKIN_TEMPERATURE_F)
            val age = bundle.get(PliDetailContractV1.KEY_AGE_YEARS)
            val weight = bundle.get(PliDetailContractV1.KEY_WEIGHT_KG)
            val managedHailEnabled = bundle.get(PliDetailContractV1.KEY_MANAGED_HAIL_ENABLED)
            if ((bundle.containsKey(PliDetailContractV1.KEY_HEART_RATE_BPM) && hr !is Int) ||
                (bundle.containsKey(PliDetailContractV1.KEY_SKIN_TEMPERATURE_F) && temperature !is Float) ||
                (bundle.containsKey(PliDetailContractV1.KEY_AGE_YEARS) && age !is Int) ||
                (bundle.containsKey(PliDetailContractV1.KEY_WEIGHT_KG) && weight !is Int) ||
                (bundle.containsKey(PliDetailContractV1.KEY_MANAGED_HAIL_ENABLED) && managedHailEnabled !is Boolean)
            ) return null
            return PliSnapshotV1(requestId, eventTime, deviceUid, callsign, physioTime, emergency,
                hr as? Int, temperature as? Float, age as? Int, weight as? Int, managedHailEnabled as? Boolean)
        }
    }
}

/** Structured values only; host validates and escapes them when writing XML. */
data class PliDetailV1(val tag: String, val attributes: Map<String, String>, val text: String? = null) {
    override fun toString(): String = "PliDetailV1([redacted])"

    fun toBundle(): Bundle = Bundle().apply {
        putString(PliDetailContractV1.KEY_TAG, tag)
        putBundle(PliDetailContractV1.KEY_ATTRIBUTES, Bundle().apply {
            attributes.forEach { (name, value) -> putString(name, value) }
        })
        text?.let { putString(PliDetailContractV1.KEY_TEXT, it) }
    }
}
