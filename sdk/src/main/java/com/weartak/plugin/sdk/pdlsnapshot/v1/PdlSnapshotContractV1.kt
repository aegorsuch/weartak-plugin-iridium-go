package com.weartak.plugin.sdk.pdlsnapshot.v1

import android.os.BadParcelableException
import android.os.Bundle
import android.os.ParcelFormatException
import com.weartak.plugin.sdk.pdltransfer.v1.PdlTransferContractV1

/**
 * Dedicated one-time identity and settings migration wire, not a generic
 * transport or a live policy API. The SDK implements no authentication,
 * persistence, policy enforcement or migration.
 *
 * A host durably freezes identity writers and captures source, enabled state,
 * Community identity and retained custom identity as one serialized immutable
 * snapshot. Enabled is point-in-time only: the host retains live policy
 * authority and reconciles the latest revision separately before promotion.
 * Preserve exact UTF-16 code units, including empty, invalid and
 * unpaired-surrogate legacy values; custom null differs from empty. Each string
 * is bounded separately. Reject oversized values, never truncate or log them.
 * The selected effective identity is Community for COMMUNITY, otherwise custom
 * or empty if custom is null. Do not silently substitute another identity.
 *
 * Authenticate actual Binder UID, package, current signer, session, binding and
 * callback on every call. Return a fresh nonce and immutable snapshot; retries
 * for the same live transfer return identical fields and nonce. The plugin
 * durably stages and reads back the complete snapshot before ACK, and preserves
 * its immutable original migration receipt separately from mutable settings.
 * The host revalidates the immutable snapshot and identity writer fence on ACK
 * and retains originals; later enabled-policy updates do not alter the original
 * snapshot. An ACK is an authenticated plugin attestation, not independent
 * persistence proof. Lost responses, timeout or death remain uncertain.
 *
 * The enabled snapshot is not a substitute for ongoing managed policy, lock
 * or trusted update enforcement. Production cutover remains blocked until
 * those authorities, safe shutdown and recovery are implemented and verified.
 */
object PdlSnapshotContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.pdlsnapshot.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.pdlsnapshot.v1"

    const val KEY_CODE = "code"
    const val KEY_TRANSFER_ID = "transferId"
    const val KEY_ENABLED = "enabled"
    const val KEY_SOURCE = "source"
    const val KEY_COMMUNITY_IDENTITY = "communityIdentity"
    const val KEY_CUSTOM_IDENTITY = "customIdentity"
    const val KEY_NONCE = "nonce"

    const val COMMUNITY = PdlTransferContractV1.COMMUNITY
    const val CUSTOM = PdlTransferContractV1.CUSTOM
    const val NONCE_BYTES = PdlTransferContractV1.NONCE_BYTES
    const val MAX_IDENTITY_UTF16_UNITS = PdlTransferContractV1.MAX_IDENTITY_UTF16_UNITS

    const val OK = PdlTransferContractV1.OK
    const val INVALID_ARGUMENT = PdlTransferContractV1.INVALID_ARGUMENT
    const val UNAUTHORIZED = PdlTransferContractV1.UNAUTHORIZED
    const val INACTIVE_SESSION = PdlTransferContractV1.INACTIVE_SESSION
    const val MISSING = PdlTransferContractV1.MISSING
    const val CHANGED = PdlTransferContractV1.CHANGED
    const val BUSY = PdlTransferContractV1.BUSY
    const val TOO_LARGE = PdlTransferContractV1.TOO_LARGE
    const val UNAVAILABLE = PdlTransferContractV1.UNAVAILABLE
    const val INTERNAL_ERROR = PdlTransferContractV1.INTERNAL_ERROR
    const val UNCERTAIN = PdlTransferContractV1.UNCERTAIN

    /** Checks metadata shape and bounds only, not auth, policy or persistence. */
    fun isValidReadResult(result: Bundle?, expectedTransferId: String): Boolean = try {
        validReadResult(result, expectedTransferId)
    } catch (_: BadParcelableException) {
        false
    } catch (_: ParcelFormatException) {
        false
    }

    @Suppress("DEPRECATION")
    private fun validReadResult(result: Bundle?, expectedTransferId: String): Boolean {
        if (result == null || !PdlTransferContractV1.isValidTransferId(expectedTransferId)) return false
        val code = result.get(KEY_CODE) as? Int ?: return false
        if (code !in OK..UNCERTAIN) return false
        if (code != OK) return result.keySet() == setOf(KEY_CODE)
        if (result.keySet() != setOf(
                KEY_CODE, KEY_TRANSFER_ID, KEY_ENABLED, KEY_SOURCE,
                KEY_COMMUNITY_IDENTITY, KEY_CUSTOM_IDENTITY, KEY_NONCE,
            )
        ) return false
        if (result.get(KEY_TRANSFER_ID) != expectedTransferId || result.get(KEY_ENABLED) !is Boolean) return false
        val source = result.get(KEY_SOURCE) as? Int ?: return false
        if (source != COMMUNITY && source != CUSTOM) return false
        val community = result.get(KEY_COMMUNITY_IDENTITY) as? String ?: return false
        val custom = result.get(KEY_CUSTOM_IDENTITY)
        if (custom != null && custom !is String) return false
        val nonce = result.get(KEY_NONCE) as? ByteArray ?: return false
        return community.length <= MAX_IDENTITY_UTF16_UNITS &&
            (custom == null || (custom as String).length <= MAX_IDENTITY_UTF16_UNITS) &&
            nonce.size == NONCE_BYTES
    }
}
