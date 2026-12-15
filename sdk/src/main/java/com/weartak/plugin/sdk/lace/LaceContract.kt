package com.weartak.plugin.sdk.lace

import com.weartak.plugin.sdk.lace.model.LaceReportParcel

/** Optional host-owned LACE extension advertised in PluginInitParcel.hostExtras. */
object LaceContract {
    const val EXTRA_CAPABILITY = "laceV1"
    const val EXTRA_CONTROL = "laceControlV1"

    const val GREEN = "GREEN"
    const val YELLOW = "YELLOW"
    const val RED = "RED"
    const val BLACK = "BLACK"
    const val MAX_TEXT_CHARS = 512
    const val MAX_MUTATION_ID_CHARS = 128

    fun isValidMutationId(value: String?): Boolean =
        value != null && value.length in 1..MAX_MUTATION_ID_CHARS &&
            value.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' || it == '-' }

    fun isValidNote(value: String?): Boolean {
        if (value == null) return true
        if (value.length > MAX_TEXT_CHARS) return false
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (Character.isISOControl(char) || char == '\uFFFE' || char == '\uFFFF') return false
            if (Character.isHighSurrogate(char)) {
                if (index + 1 >= value.length || !Character.isLowSurrogate(value[index + 1])) return false
                index++
            } else if (Character.isLowSurrogate(char)) {
                return false
            }
            index++
        }
        return true
    }

    fun isValidReport(report: LaceReportParcel): Boolean {
        val statuses = setOf(GREEN, YELLOW, RED, BLACK)
        return report.liquid in statuses && report.ammo in statuses &&
            report.casualty in statuses && report.equipment in statuses &&
            report.urgentWia in 0..99 && report.priorityWia in 0..99 &&
            report.routineWia in 0..99 && report.kia in 0..99 &&
            isValidNote(report.liquidNeeds) && isValidNote(report.ammoDetails) &&
            isValidNote(report.equipmentNotes)
    }
}
