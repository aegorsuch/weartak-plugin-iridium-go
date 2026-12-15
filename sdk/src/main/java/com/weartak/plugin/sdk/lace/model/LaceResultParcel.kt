package com.weartak.plugin.sdk.lace.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** OK requires accepted=true and a persisted authoritative state. */
@Parcelize
data class LaceResultParcel(
    val accepted: Boolean,
    val code: Int,
    val state: LaceStateParcel?,
) : Parcelable

object LaceResultCode {
    const val OK = 0
    const val REVISION_CONFLICT = 1
    const val INVALID_REQUEST = 2
    const val UNAUTHORIZED = 3
    const val INACTIVE_SESSION = 4
    const val PERSISTENCE_FAILED = 5
}
