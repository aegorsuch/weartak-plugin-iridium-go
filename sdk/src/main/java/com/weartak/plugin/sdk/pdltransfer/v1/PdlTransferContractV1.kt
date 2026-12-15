package com.weartak.plugin.sdk.pdltransfer.v1

import android.os.BadParcelableException
import android.os.Bundle
import android.os.ParcelFormatException
import com.weartak.plugin.sdk.community.v1.CommunityIdentityContract
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/** Wire shapes only; this SDK does not implement authentication or migration. */
object PdlTransferContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.pdltransfer.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.pdltransfer.v1"

    const val KEY_CODE = "code"
    const val KEY_TRANSFER_ID = "transferId"
    const val KEY_SOURCE = "source"
    const val KEY_IDENTITY = "identity"
    const val KEY_NONCE = "nonce"

    const val COMMUNITY = 1
    const val CUSTOM = 2
    const val NONCE_BYTES = 16
    const val MAX_TRANSFER_ID_BYTES = 128
    const val MAX_IDENTITY_UTF16_UNITS = CommunityIdentityContract.MAX_IDENTITY_LENGTH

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

    fun isValidTransferId(value: String?): Boolean {
        if (value == null || value.isBlank() || value.length > MAX_TRANSFER_ID_BYTES ||
            value.any { it.isISOControl() }
        ) return false
        val encoder = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            encoder.encode(CharBuffer.wrap(value)).remaining() <= MAX_TRANSFER_ID_BYTES
        } catch (_: java.nio.charset.CharacterCodingException) {
            false
        }
    }

    /**
     * Checks Bundle shape and bounds only. Empty or invalid identities are valid
     * migration data; startup must independently validate the selected identity.
     */
    fun isValidReadResult(result: Bundle?, expectedTransferId: String): Boolean = try {
        validReadResult(result, expectedTransferId)
    } catch (_: BadParcelableException) {
        false
    } catch (_: ParcelFormatException) {
        false
    }

    @Suppress("DEPRECATION")
    private fun validReadResult(result: Bundle?, expectedTransferId: String): Boolean {
        if (result == null || !isValidTransferId(expectedTransferId)) return false
        val code = result.get(KEY_CODE) as? Int ?: return false
        if (code !in OK..UNCERTAIN) return false
        if (code != OK) return result.keySet() == setOf(KEY_CODE)
        if (result.keySet() != setOf(KEY_CODE, KEY_TRANSFER_ID, KEY_SOURCE, KEY_IDENTITY, KEY_NONCE)) return false
        if (result.get(KEY_TRANSFER_ID) != expectedTransferId) return false
        val source = result.get(KEY_SOURCE) as? Int ?: return false
        if (source != COMMUNITY && source != CUSTOM) return false
        val identity = result.get(KEY_IDENTITY) as? String ?: return false
        val nonce = result.get(KEY_NONCE) as? ByteArray ?: return false
        return identity.length <= MAX_IDENTITY_UTF16_UNITS && nonce.size == NONCE_BYTES
    }
}
