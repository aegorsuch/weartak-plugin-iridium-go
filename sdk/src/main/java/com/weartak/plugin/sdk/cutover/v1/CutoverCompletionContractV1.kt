package com.weartak.plugin.sdk.cutover.v1

import android.os.BadParcelableException
import android.os.Bundle
import android.os.ParcelFormatException

/**
 * One-time migration completion wire only. The SDK implements no persistence,
 * authentication, locking, migration or readiness promotion.
 *
 * Before transfer, the host atomically persists PREPARED and the identity-writer
 * freeze with a cutover ID from 16 cryptographically random bytes. It separately
 * establishes the durable point writer fence and captures both frozen stores.
 * Legacy originals remain intact; the host must not restart a bundled owner or
 * unfreeze after migration begins.
 *
 * In the authenticated preactivation binding, the plugin imports and reads
 * back PDL and paired points, obtains both confirmed transfer acknowledgements,
 * then persists and reads back its immutable original migration receipt with
 * this ID. Settings mutation and traffic remain closed. A commit is only the
 * authenticated plugin's attestation of that receipt: the ID is not a secret or
 * independent proof. Never construct a receipt by echoing a read ID.
 *
 * For the first commit the host revalidates the live session, actual caller
 * UID, package, current signer, binding and callback, both acknowledgements,
 * frozen snapshots and durable writer fence; it atomically persists COMPLETED
 * before OK. For an already COMPLETED cutover, a matching authenticated commit
 * after the plugin independently verifies its original receipt may establish
 * a grant for this binding without exporting or reimporting legacy data. Missing
 * or mismatched receipt requires recovery, including after reset or reinstall.
 *
 * Serialize reads, commits and revocation. A lost or timed-out commit is
 * uncertain: revoke and drain the old attempt before reauthentication or
 * retry. A PREPARED read alone cannot prove an earlier commit cannot still
 * complete. COMPLETED plus a matching durable receipt reconciles migration
 * only, never promotion or in-flight drain. A separate readiness promotion
 * requires the binding's reconciliation grant; lost promotion still requires
 * revoke and drain, not status-only inference. Do not log IDs or identity data.
 */
object CutoverCompletionContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.cutover.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.cutover.v1"

    const val KEY_CODE = "code"
    const val KEY_PHASE = "phase"
    const val KEY_CUTOVER_ID = "cutoverId"

    const val PREPARED = 1
    const val COMPLETED = 2

    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val RECOVERY_REQUIRED = 4
    const val BUSY = 5
    const val UNAVAILABLE = 6
    const val UNCERTAIN = 7

    fun isValidCutoverId(value: String?): Boolean =
        value != null && value.length == 32 && value.all { it in '0'..'9' || it in 'a'..'f' }

    /** Checks metadata shape only, not receipt integrity, authentication or drain. */
    fun isValidReadResult(result: Bundle?): Boolean = try {
        validReadResult(result)
    } catch (_: BadParcelableException) {
        false
    } catch (_: ParcelFormatException) {
        false
    }

    @Suppress("DEPRECATION")
    private fun validReadResult(result: Bundle?): Boolean {
        if (result == null) return false
        val code = result.get(KEY_CODE) as? Int ?: return false
        if (code !in OK..UNCERTAIN) return false
        if (code != OK) return result.keySet() == setOf(KEY_CODE)
        if (result.keySet() != setOf(KEY_CODE, KEY_PHASE, KEY_CUTOVER_ID)) return false
        val phase = result.get(KEY_PHASE) as? Int ?: return false
        return phase in PREPARED..COMPLETED && isValidCutoverId(result.get(KEY_CUTOVER_ID) as? String)
    }
}
