package com.weartak.plugin.sdk.dittostartup.v1

import android.os.BadParcelableException
import android.os.Bundle
import android.os.ParcelFormatException
import com.weartak.plugin.sdk.community.v1.CommunityIdentityContract
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/**
 * Separate host control, not a runtime data API. This contract does not implement
 * authentication, a read registry, ownership, or native shutdown.
 */
object DittoStartupIdentityContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.ditto.startupIdentity.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.ditto.startupIdentity.v1"

    const val KEY_CODE = "code"
    const val KEY_READ_ID = "readId"
    const val KEY_UID = "uid"
    const val KEY_IDENTITY = "identity"
    const val KEY_NONCE = "nonce"

    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_LEASE = 3
    const val NOT_READY = 4
    const val BUSY = 5
    const val PENDING = 6
    const val UNCERTAIN = 7
    const val INTERNAL_ERROR = 8

    const val USED = 1
    const val DISCARDED = 2
    const val NONCE_BYTES = 16
    const val MAX_UID_UTF16_UNITS = 512
    const val MAX_UID_UTF8_BYTES = 1_536

    /**
     * Checks only response shape and bounds, never caller identity or read ownership.
     * A failure must contain no UID, identity, nonce, or additional fields.
     */
    fun isValidReadResult(result: Bundle?, expectedReadId: Long): Boolean = try {
        hasValidReadResultShape(result, expectedReadId)
    } catch (_: BadParcelableException) {
        false
    } catch (_: ParcelFormatException) {
        false
    }

    @Suppress("DEPRECATION")
    private fun hasValidReadResultShape(result: Bundle?, expectedReadId: Long): Boolean {
        if (result == null || expectedReadId <= 0) return false
        val code = result.get(KEY_CODE) as? Int ?: return false
        if (code !in OK..INTERNAL_ERROR) return false
        if (code != OK) return result.keySet() == setOf(KEY_CODE)
        if (result.keySet() != setOf(KEY_CODE, KEY_READ_ID, KEY_UID, KEY_IDENTITY, KEY_NONCE)) return false
        if (result.get(KEY_READ_ID) != expectedReadId) return false
        val uid = result.get(KEY_UID) as? String ?: return false
        val identity = result.get(KEY_IDENTITY) as? String ?: return false
        val nonce = result.get(KEY_NONCE) as? ByteArray ?: return false
        return isValidUid(uid) &&
            identity.isNotBlank() &&
            identity.length <= CommunityIdentityContract.MAX_IDENTITY_LENGTH &&
            isWellFormedUtf8(identity, CommunityIdentityContract.MAX_IDENTITY_LENGTH * 3) &&
            nonce.size == NONCE_BYTES
    }

    private fun isValidUid(uid: String): Boolean =
        uid.isNotBlank() &&
            uid.length <= MAX_UID_UTF16_UNITS &&
            uid.none { it.isISOControl() } &&
            isWellFormedUtf8(uid, MAX_UID_UTF8_BYTES)

    private fun isWellFormedUtf8(value: String, maxBytes: Int): Boolean {
        val encoder = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            encoder.encode(CharBuffer.wrap(value)).remaining() <= maxBytes
        } catch (_: java.nio.charset.CharacterCodingException) {
            false
        }
    }
}
