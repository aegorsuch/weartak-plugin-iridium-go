package com.weartak.plugin.sdk.point.v1

import android.os.Parcelable
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.parcelize.Parcelize

/** Optional point-specific protocol; neither endpoint is implemented by the SDK. */
object PointContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.point.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.point.v1"

    const val HOST_TO_PLUGIN = 1
    const val PLUGIN_TO_HOST = 2
    const val UPSERT = 1
    const val DELETE = 2

    const val PAYLOAD_NONE = 0
    const val PAYLOAD_COT_UTF8 = 1
    const val PAYLOAD_POINT_RECORD_JSON_V1 = 2
    const val MAX_COT_BYTES = 256 * 1024
    const val MAX_POINT_RECORD_BYTES = 384 * 1024
    const val MAX_ID_BYTES = 128
    const val MAX_TEXT_UTF16_UNITS = 512
    const val MAX_TEXT_UTF8_BYTES = 1536
    const val MAX_EPOCH_MILLIS = 253402300799999L

    const val REGISTERED = 0
    const val REGISTER_INVALID = 1
    const val REGISTER_UNAUTHORIZED = 2
    const val REGISTER_INACTIVE = 3
    const val REGISTER_BUSY = 4
    const val REGISTER_UNAVAILABLE = 5

    const val LOCAL_PROCESSED = 0
    const val DURABLE_COMMITTED = 1
    const val RETRYABLE = 2
    const val REJECTED = 3
    const val UNKNOWN = 4
    const val LOCAL_POINT_PROTECTED = 5

    /**
     * Structural checks only. Implementations must authenticate the caller, fence
     * the session, and validate the point and its payload before any side effect.
     */
    fun isValidOperation(operation: PointOperationV1?, hasPayload: Boolean): Boolean {
        if (operation == null ||
            operation.direction !in HOST_TO_PLUGIN..PLUGIN_TO_HOST ||
            operation.kind !in UPSERT..DELETE ||
            !validText(operation.operationId, MAX_ID_BYTES, MAX_ID_BYTES) ||
            !validText(operation.owner, MAX_TEXT_UTF16_UNITS, MAX_TEXT_UTF8_BYTES) ||
            !validText(operation.pointUid, MAX_TEXT_UTF16_UNITS, MAX_TEXT_UTF8_BYTES) ||
            operation.eventTimeMillis !in 1..MAX_EPOCH_MILLIS
        ) return false
        if (operation.peer != null && !validText(operation.peer, MAX_TEXT_UTF16_UNITS, MAX_TEXT_UTF8_BYTES)) return false
        if (operation.direction == PLUGIN_TO_HOST && operation.peer == null) return false
        if (operation.direction == HOST_TO_PLUGIN && operation.peer != null) return false
        if (operation.authorCallsign != null &&
            !validText(operation.authorCallsign, MAX_TEXT_UTF16_UNITS, MAX_TEXT_UTF8_BYTES)
        ) return false
        if (operation.direction == HOST_TO_PLUGIN && operation.kind == UPSERT && operation.authorCallsign == null) return false
        if (operation.revision != null && !validRevision(operation.revision)) return false
        if (operation.revision == null && !(operation.direction == HOST_TO_PLUGIN && operation.kind == UPSERT)) return false
        if (operation.kind == UPSERT && operation.deletedAtMillis != 0L) return false
        if (operation.kind == DELETE && operation.deletedAtMillis !in operation.eventTimeMillis..MAX_EPOCH_MILLIS) return false

        val expectedKind = when {
            operation.kind == UPSERT -> PAYLOAD_COT_UTF8
            operation.direction == HOST_TO_PLUGIN -> PAYLOAD_POINT_RECORD_JSON_V1
            else -> PAYLOAD_NONE
        }
        if (operation.payloadKind != expectedKind) return false
        return when (expectedKind) {
            PAYLOAD_NONE -> !hasPayload && operation.payloadLength == 0
            PAYLOAD_COT_UTF8 -> hasPayload && operation.payloadLength in 1..MAX_COT_BYTES
            PAYLOAD_POINT_RECORD_JSON_V1 -> hasPayload && operation.payloadLength in 1..MAX_POINT_RECORD_BYTES
            else -> false
        }
    }

    /** A result is not proof of persistence; the receiver must implement that guarantee. */
    fun isValidResult(operation: PointOperationV1, result: PointResultV1?): Boolean {
        if (result == null || result.code !in LOCAL_PROCESSED..LOCAL_POINT_PROTECTED) return false
        if (result.code == LOCAL_POINT_PROTECTED &&
            (operation.direction != PLUGIN_TO_HOST || operation.kind != DELETE)
        ) return false
        val completed = result.code == LOCAL_PROCESSED || result.code == DURABLE_COMMITTED
        val needsRevision = completed && operation.direction == HOST_TO_PLUGIN && operation.kind == UPSERT
        return if (needsRevision) {
            validRevision(result.revision) && (operation.revision == null || operation.revision == result.revision)
        } else {
            result.revision == null
        }
    }

    private fun validRevision(value: String?): Boolean =
        value != null && value.length == 64 && value.all { it in '0'..'9' || it in 'a'..'f' }

    private fun validText(value: String, maxUnits: Int, maxBytes: Int): Boolean {
        if (value.isBlank() || value.length > maxUnits || value.any { it.isISOControl() }) return false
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

@Parcelize
data class PointOperationV1(
    val direction: Int,
    val kind: Int,
    val operationId: String,
    val peer: String?,
    val owner: String,
    val pointUid: String,
    val revision: String?,
    val eventTimeMillis: Long,
    val deletedAtMillis: Long,
    val authorCallsign: String?,
    val payloadKind: Int,
    val payloadLength: Int,
) : Parcelable {
    override fun toString(): String = "PointOperationV1([redacted])"
}

@Parcelize
data class PointResultV1(
    val code: Int,
    val revision: String? = null,
) : Parcelable {
    override fun toString(): String = "PointResultV1(code=$code, revision=[redacted])"
}
