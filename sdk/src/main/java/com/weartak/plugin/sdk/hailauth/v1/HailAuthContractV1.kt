package com.weartak.plugin.sdk.hailauth.v1

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class HailAuthStateV1(
    val version: Int,
    val nonce: ByteArray,
    val pluginGeneration: Long,
    val coreGeneration: Long,
    val managedPolicy: Int,
    val corePolicy: Int,
    val localChoice: Int,
    val readiness: Int,
    val barrier: Int,
) : Parcelable

@Parcelize
data class HailAuthResultV1(
    val code: Int,
    val state: HailAuthStateV1?,
) : Parcelable

/**
 * Optional, authenticated same-binding HAIL coordination metadata. Shape validation is
 * not authentication, authorization, a drain implementation, or proof of delivery.
 */
object HailAuthContractV1 {
    const val VERSION = 1
    const val NONCE_SIZE = 16
    const val EXTRA_VERSION = "com.weartak.plugin.hailauth.version"
    const val EXTRA_NONCE = "com.weartak.plugin.hailauth.nonce"
    const val EXTRA_CONTROL = "com.weartak.plugin.hailauth.control"
    const val KEY_PLUGIN_GENERATION = "com.weartak.plugin.hailauth.pluginGeneration"
    const val KEY_CORE_GENERATION = "com.weartak.plugin.hailauth.coreGeneration"

    const val OK = 0
    const val PENDING = 1
    const val INVALID = 2
    const val UNAUTHORIZED = 3
    const val INACTIVE_SESSION = 4
    const val STALE = 5
    const val CONFLICT = 6
    const val UNAVAILABLE = 7
    const val UNCERTAIN = 8

    const val POLICY_UNSET = 0
    const val POLICY_ENABLED = 1
    const val POLICY_DISABLED = 2
    const val POLICY_INVALID = 3
    const val POLICY_UNAVAILABLE = 4

    const val LOCAL_UNSET = 0
    const val LOCAL_ENABLED = 1
    const val LOCAL_DISABLED = 2

    const val READY_HOST = 1
    const val READY_LICENSE = 2
    const val READY_COMBAT_ID = 4
    const val READY_LIFECYCLE = 8
    const val READY_ALL = READY_HOST or READY_LICENSE or READY_COMBAT_ID or READY_LIFECYCLE

    const val BARRIER_PENDING = 0
    const val BARRIER_DRAINED = 1

    fun isValidState(state: HailAuthStateV1?): Boolean {
        if (state == null || state.version != VERSION || state.nonce.size != NONCE_SIZE ||
            state.pluginGeneration <= 0 || state.coreGeneration < 0 ||
            state.managedPolicy !in POLICY_UNSET..POLICY_UNAVAILABLE ||
            state.corePolicy !in POLICY_UNSET..POLICY_UNAVAILABLE ||
            state.localChoice !in LOCAL_UNSET..LOCAL_DISABLED ||
            state.readiness < 0 || state.readiness and READY_ALL != state.readiness ||
            state.barrier !in BARRIER_PENDING..BARRIER_DRAINED
        ) return false
        return state.coreGeneration != 0L ||
            (state.corePolicy == POLICY_UNAVAILABLE && state.barrier == BARRIER_PENDING)
    }

    /** Validates result shape only; callers must authenticate and correlate the live binding. */
    fun isValidResult(result: HailAuthResultV1?): Boolean {
        if (result == null || result.code !in OK..UNCERTAIN) return false
        if (result.code != OK && result.code != PENDING) return result.state == null
        val state = result.state
        return isValidState(state) && (result.code != PENDING || state?.barrier == BARRIER_PENDING)
    }

    fun matchesTuple(
        state: HailAuthStateV1?,
        nonce: ByteArray,
        pluginGeneration: Long,
        coreGeneration: Long,
    ): Boolean =
        isValidState(state) && nonce.size == NONCE_SIZE &&
            state!!.nonce.contentEquals(nonce) &&
            state.pluginGeneration == pluginGeneration && state.coreGeneration == coreGeneration
}
