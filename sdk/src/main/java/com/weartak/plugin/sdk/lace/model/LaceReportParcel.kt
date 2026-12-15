package com.weartak.plugin.sdk.lace.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class LaceReportParcel(
    val liquid: String,
    val ammo: String,
    val casualty: String,
    val equipment: String,
    val urgentWia: Int,
    val priorityWia: Int,
    val routineWia: Int,
    val kia: Int,
    val liquidNeeds: String?,
    val ammoDetails: String?,
    val equipmentNotes: String?,
) : Parcelable
