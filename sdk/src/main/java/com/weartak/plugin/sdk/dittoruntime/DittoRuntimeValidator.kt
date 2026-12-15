package com.weartak.plugin.sdk.dittoruntime

import com.weartak.plugin.sdk.dittoruntime.model.DittoChatParcel
import com.weartak.plugin.sdk.dittoruntime.model.DittoCotParcel
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction

/** Shape and byte limits only; implementations must also validate domain semantics. */
object DittoRuntimeValidator {
    fun isValidCot(cot: DittoCotParcel?): Boolean =
        cot != null && validText(cot.xml, DittoRuntimeContract.MAX_COT_UTF8_BYTES)

    fun isValidChat(chat: DittoChatParcel?): Boolean =
        chat != null &&
            validText(chat.conversationId, DittoRuntimeContract.MAX_CHAT_ID_UTF8_BYTES) &&
            validText(chat.messageId, DittoRuntimeContract.MAX_CHAT_ID_UTF8_BYTES) &&
            validText(chat.text, DittoRuntimeContract.MAX_CHAT_TEXT_UTF8_BYTES) &&
            chat.sentAtEpochMillis >= 0

    private fun validText(text: String, maxBytes: Int): Boolean {
        if (text.isBlank() || text.length > maxBytes) return false
        val encoder = Charsets.UTF_8.newEncoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            encoder.encode(CharBuffer.wrap(text)).remaining() <= maxBytes
        } catch (_: java.nio.charset.CharacterCodingException) {
            false
        }
    }
}
