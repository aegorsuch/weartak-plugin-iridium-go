package com.weartak.plugin.sdk.lace.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** Authoritative persisted snapshot and host-computed reporting availability. */
@Parcelize
data class LaceStateParcel(
    val revision: Long,
    val report: LaceReportParcel?,
    val savedAtEpochMillis: Long?,
    val active: Boolean,
    val contributing: Boolean,
    val lastMutationId: String?,
) : Parcelable
