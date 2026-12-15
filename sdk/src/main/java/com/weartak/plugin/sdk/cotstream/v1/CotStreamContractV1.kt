package com.weartak.plugin.sdk.cotstream.v1

import android.os.Parcelable
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import kotlinx.parcelize.Parcelize

/**
 * Optional, independently negotiated CoT stream wire shapes only.
 *
 * This profile is restricted to authorized PLI, chat and alert events. Points
 * use their typed protocol. Credentials, enrollment, identity provisioning,
 * privileged commands and unclassified events are excluded. Origin and
 * category are hints, not authorization: implementations must authenticate the
 * actual Binder UID, package, current signer, binding and callback and
 * independently enforce a structural and semantic
 * policy against the trusted producer or collection and the complete payload.
 * The SDK does not implement that policy or claim it exists.
 *
 * Both endpoints use the same live promoted transport session. Registration
 * links one endpoint to death, requires callbacks ready before admission and
 * must not replace an endpoint or reset accounting. Atomically select the route
 * and reserve message IDs and capacity across inline and stream paths. A retry
 * must preserve every metadata field and exact bytes with a fresh descriptor;
 * a matching duplicate cannot trigger a second dispatch, while a changed
 * metadata field or digest is a conflict.
 *
 * Senders provide a fresh read-only regular-file descriptor at offset zero for
 * an immutable payload. Receivers verify descriptor type and access mode, bound
 * and cancel work, verify length, digest, strict UTF-8 and exact EOF, and close
 * descriptors on every path. Recheck identity, session and admission before
 * side effects. Registration failure or uncertainty, timeout, death or closure
 * requires admission revocation, cancellation and descriptor closure followed
 * by proven drain in both directions before reuse or restart.
 * Peer and source are attribution, not proof of remote authorship.
 *
 * ADMITTED_VOLATILE means queued locally; LOCAL_PROCESSED means local processing
 * completed. Neither means durable storage or peer delivery. DUPLICATE does not
 * establish completion. An uncertain reply must not trigger blind fallback or
 * redelivery; safely reconcile the same session or revoke and prove drain.
 * CHANNEL_SUBMITTED requires a confirmed local Ditto write and shared delivery
 * accounting; merely admitting a request does not satisfy it.
 */
object CotStreamContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.cotstream.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.cotstream.v1"

    const val HOST_LOCAL = 1
    const val HOST_TAK_INGRESS = 2
    const val PLUGIN_REMOTE = 3
    const val PLI = 1
    const val CHAT = 2
    const val ALERT = 3
    const val COT_XML_UTF8 = 1

    const val MAX_PAYLOAD_BYTES = 256 * 1024
    const val DIGEST_BYTES = 32
    const val MAX_ID_BYTES = 128
    const val MAX_ATTRIBUTION_UTF16_UNITS = 512
    const val MAX_ATTRIBUTION_UTF8_BYTES = 1536
    const val MAX_EPOCH_MILLIS = 253402300799999L

    const val REGISTERED = 0
    const val REGISTER_INVALID = 1
    const val REGISTER_UNAUTHORIZED = 2
    const val REGISTER_INACTIVE = 3
    const val REGISTER_BUSY = 4
    const val REGISTER_UNAVAILABLE = 5
    const val REGISTER_UNSUPPORTED = 6

    const val ADMITTED_VOLATILE = 0
    const val LOCAL_PROCESSED = 1
    const val INVALID_ARGUMENT = 2
    const val UNAUTHORIZED = 3
    const val INACTIVE_SESSION = 4
    const val BUSY = 5
    const val UNSUPPORTED = 6
    const val DUPLICATE = 7
    const val CONFLICT = 8
    const val UNCERTAIN = 9

    /** Shape only; the endpoint must separately authenticate and validate content. */
    fun isValidMessage(message: CotStreamMessageV1?, hostToPlugin: Boolean): Boolean {
        if (message == null ||
            !validText(message.messageId, MAX_ID_BYTES, MAX_ID_BYTES) ||
            !validText(message.channelId, MAX_ID_BYTES, MAX_ID_BYTES) ||
            !validAttribution(message.senderUid) ||
            message.category !in PLI..ALERT ||
            message.payloadKind != COT_XML_UTF8 ||
            message.payloadLength !in 1..MAX_PAYLOAD_BYTES ||
            message.digest.size != DIGEST_BYTES
        ) return false
        if (listOf(
                message.recipientUid, message.senderCallsign, message.workspaceId,
                message.externalId, message.peer, message.source,
            ).any { it != null && !validAttribution(it) }
        ) return false
        if (message.sentAtEpochMillis?.let { it !in 0..MAX_EPOCH_MILLIS } == true) return false
        return if (hostToPlugin) {
            message.origin in HOST_LOCAL..HOST_TAK_INGRESS &&
                message.deadlineEpochMillis?.let { it in 1..MAX_EPOCH_MILLIS } == true
        } else {
            message.origin == PLUGIN_REMOTE && message.peer != null && message.deadlineEpochMillis == null
        }
    }

    fun isValidResult(expectedMessageId: String, result: CotStreamResultV1?): Boolean {
        if (!validText(expectedMessageId, MAX_ID_BYTES, MAX_ID_BYTES) ||
            result == null || result.code !in ADMITTED_VOLATILE..UNCERTAIN
        ) return false
        return result.messageId == expectedMessageId ||
            (result.code == INVALID_ARGUMENT && result.messageId == null)
    }

    private fun validAttribution(value: String): Boolean =
        validText(value, MAX_ATTRIBUTION_UTF16_UNITS, MAX_ATTRIBUTION_UTF8_BYTES)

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
data class CotStreamMessageV1(
    val messageId: String,
    val channelId: String,
    val origin: Int,
    val category: Int,
    val payloadKind: Int,
    val senderUid: String,
    val recipientUid: String?,
    val senderCallsign: String?,
    val workspaceId: String?,
    val externalId: String?,
    val sentAtEpochMillis: Long?,
    val deadlineEpochMillis: Long?,
    val peer: String?,
    val source: String?,
    val payloadLength: Int,
    val digest: ByteArray,
) : Parcelable {
    override fun toString(): String = "CotStreamMessageV1([redacted])"
}

@Parcelize
data class CotStreamResultV1(
    val code: Int,
    val messageId: String?,
) : Parcelable {
    override fun toString(): String = "CotStreamResultV1(code=$code, messageId=[redacted])"
}
