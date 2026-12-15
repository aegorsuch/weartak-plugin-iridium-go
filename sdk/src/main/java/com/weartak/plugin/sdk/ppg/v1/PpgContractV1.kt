package com.weartak.plugin.sdk.ppg.v1

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** Optional host-owned raw PPG stream, negotiated through PluginInitParcel.hostExtras. */
object PpgContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.ppg.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.ppg.v1"

    const val MAX_SUBSCRIPTION_ID_CHARS = 64
    const val MAX_SAMPLES_PER_BATCH = 128
    const val MAX_REASON_CHARS = 256

    const val OK = 0
    const val INVALID_REQUEST = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val BUSY = 4
    const val UNAVAILABLE = 5

    const val SOURCE_UNKNOWN = 0
    const val SOURCE_SAMSUNG_PPG_ON_DEMAND = 1

    const val WORN_UNKNOWN = 0
    const val WORN = 1
    const val NOT_WORN = 2

    const val IDLE = 0
    const val STARTING = 1
    const val SAMPLING = 2
    const val STOPPING = 3
    const val STATE_NOT_WORN = 4
    const val STATE_UNAVAILABLE = 5
    const val ERROR = 6
}

/**
 * One original core emission. Times are callback-processing uptime and wall-clock
 * epoch milliseconds, not a sensor acquisition timestamp.
 */
@Parcelize
data class PpgSampleV1(
    val rawValue: Float?,
    val uptimeMillis: Long,
    val sourceAvailable: Boolean,
    val deviceWorn: Boolean,
    val emittedAtMillis: Long,
    val reason: String?,
) : Parcelable

/** Ordered raw samples and availability emissions, with a per-subscription batch sequence. */
@Parcelize
data class PpgBatchV1(
    val subscriptionId: String,
    val sequence: Long,
    val samples: List<PpgSampleV1>,
) : Parcelable

/** Current host-owned tracker state; unknown source or worn status is not availability. */
@Parcelize
data class PpgStateV1(
    val subscriptionId: String,
    val state: Int,
    val source: Int,
    val worn: Int,
    val reason: String?,
) : Parcelable
