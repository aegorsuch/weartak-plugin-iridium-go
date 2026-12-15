package com.weartak.plugin.sdk.pointcutover.v1

import android.os.BadParcelableException
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.ParcelFormatException
import com.weartak.plugin.sdk.pdltransfer.v1.PdlTransferContractV1

/**
 * Paired point migration wire shapes only; implementations provide authentication,
 * bounded I/O, persistence, lifecycle fencing and recovery.
 *
 * A successful read supplies a fresh read-only regular-file descriptor to an
 * immutable, session-bound snapshot. Repeated reads in the same live transfer
 * return identical bytes and nonce. Receivers must copy nonce and digest, verify
 * descriptor type and access mode, enforce bounded cancellable reads and exact
 * length, EOF and SHA-256, and close every descriptor. Descriptor possession is
 * not authorization, and already delivered descriptors cannot be revoked.
 *
 * The frame is ASCII "WTPAIR01", then big-endian unsigned 32-bit version 1,
 * local count and watermark count. Local records precede watermark records;
 * each store has strictly ascending unique keys. Each record is 64 lowercase
 * ASCII hexadecimal key bytes, a big-endian unsigned 32-bit JSON byte length,
 * then exact strict UTF-8 JSON bytes. Reject malformed UTF-8, surrogate
 * replacement, invalid records, overflow, duplicates and trailing bytes.
 *
 * ACK is an authenticated plugin attestation, not independent proof of
 * persistence. The plugin must durably import and read back both stores and a
 * completion marker before ACK; the host must recheck the complete snapshot,
 * persistent writer fence and live authenticated binding before acknowledging.
 * Originals remain intact. Lost replies, death or timeout are uncertain and must
 * not activate staged data or be resolved by assuming success.
 */
object PointCutoverContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.pointcutover.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.pointcutover.v1"

    const val KEY_CODE = "code"
    const val KEY_VERSION = "version"
    const val KEY_TRANSFER_ID = "transferId"
    const val KEY_NONCE = "nonce"
    const val KEY_PAYLOAD = "payload"
    const val KEY_LENGTH = "length"
    const val KEY_LOCAL_COUNT = "localCount"
    const val KEY_WATERMARK_COUNT = "watermarkCount"
    const val KEY_DIGEST = "digest"

    const val FRAME_MAGIC = "WTPAIR01"
    const val FRAME_HEADER_BYTES = 20
    const val RECORD_HEADER_BYTES = 68
    const val NONCE_BYTES = 16
    const val DIGEST_BYTES = 32
    const val MAX_LOCAL_RECORDS = 4096
    const val MAX_WATERMARK_RECORDS = 8192
    const val MAX_LOCAL_RECORD_BYTES = 384 * 1024
    const val MAX_STORE_JSON_BYTES = 8 * 1024 * 1024
    const val MAX_FRAME_BYTES = 17_612_820

    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val MISSING = 4
    const val CHANGED = 5
    const val BUSY = 6
    const val TOO_LARGE = 7
    const val UNAVAILABLE = 8
    const val INTERNAL_ERROR = 9
    const val UNCERTAIN = 10

    /** Checks metadata shape and bounds only, not the descriptor or frame contents. */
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
                KEY_CODE, KEY_VERSION, KEY_TRANSFER_ID, KEY_NONCE, KEY_PAYLOAD,
                KEY_LENGTH, KEY_LOCAL_COUNT, KEY_WATERMARK_COUNT, KEY_DIGEST,
            )
        ) return false
        if (result.get(KEY_VERSION) != VERSION || result.get(KEY_TRANSFER_ID) != expectedTransferId) return false
        val nonce = result.get(KEY_NONCE) as? ByteArray ?: return false
        val digest = result.get(KEY_DIGEST) as? ByteArray ?: return false
        if (nonce.size != NONCE_BYTES || digest.size != DIGEST_BYTES) return false
        if (result.get(KEY_PAYLOAD) !is ParcelFileDescriptor) return false
        val length = result.get(KEY_LENGTH) as? Long ?: return false
        val local = result.get(KEY_LOCAL_COUNT) as? Int ?: return false
        val watermarks = result.get(KEY_WATERMARK_COUNT) as? Int ?: return false
        if (local !in 0..MAX_LOCAL_RECORDS || watermarks !in 0..MAX_WATERMARK_RECORDS) return false
        val minimum = FRAME_HEADER_BYTES.toLong() + RECORD_HEADER_BYTES.toLong() * (local + watermarks)
        val maximum = minimum +
            (if (local > 0) MAX_STORE_JSON_BYTES else 0) +
            (if (watermarks > 0) MAX_STORE_JSON_BYTES else 0)
        return length in minimum..maximum && length <= MAX_FRAME_BYTES
    }
}
