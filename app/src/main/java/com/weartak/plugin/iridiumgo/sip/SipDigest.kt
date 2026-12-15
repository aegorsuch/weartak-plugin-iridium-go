package com.weartak.plugin.iridiumgo.sip

import java.security.MessageDigest
import java.util.Locale

/**
 * SIP Digest MD5 with qop=auth, as observed on the original GO!.
 * The caller must obtain a fresh challenge from the device for each session.
 */
internal object SipDigest {
    class Challenge private constructor(
        val realm: String,
        val nonce: String,
        val opaque: String?,
    ) {
        companion object {
            fun parse(header: String): Challenge {
                require(header.length <= 8192) { "Digest challenge is too large" }
                require(header.none { it == '\r' || it == '\n' || it == '\u0000' }) { "Invalid Digest challenge" }
                val prefix = Regex("^\\s*Digest\\s+", RegexOption.IGNORE_CASE).find(header)
                    ?: throw IllegalArgumentException("Expected Digest challenge")
                val params = parseParameters(header.substring(prefix.range.last + 1))
                val realm = params["realm"]?.takeIf { it.isNotEmpty() }
                    ?: throw IllegalArgumentException("Digest realm is missing")
                val nonce = params["nonce"]?.takeIf { it.isNotEmpty() }
                    ?: throw IllegalArgumentException("Digest nonce is missing")
                require(params["algorithm"]?.equals("MD5", ignoreCase = true) != false) {
                    "Unsupported Digest algorithm"
                }
                val qop = params["qop"] ?: throw IllegalArgumentException("Digest qop is missing")
                require(qop.split(',').any { it.trim().equals("auth", ignoreCase = true) }) {
                    "Digest qop=auth is required"
                }
                return Challenge(realm, nonce, params["opaque"])
            }
        }
    }

    fun authorization(
        challenge: Challenge,
        username: String,
        password: String,
        method: String,
        uri: String,
        nonceCount: Int,
        cnonce: String,
    ): String {
        require(username.isNotEmpty() && password.isNotEmpty()) { "Credentials are required" }
        require(method.isNotEmpty() && uri.isNotEmpty() && cnonce.isNotEmpty()) { "Digest input is missing" }
        require(nonceCount > 0) { "Nonce count must be positive" }
        listOf(username, password, method, uri, cnonce, challenge.realm, challenge.nonce)
            .plus(listOfNotNull(challenge.opaque))
            .forEach { value -> require(value.none { it == '\r' || it == '\n' || it == '\u0000' }) { "Invalid Digest input" } }
        val nc = String.format(Locale.ROOT, "%08x", nonceCount)
        val ha1 = md5("$username:${challenge.realm}:$password")
        val ha2 = md5("$method:$uri")
        val response = md5("$ha1:${challenge.nonce}:$nc:$cnonce:auth:$ha2")
        return buildString {
            append("Digest username=").append(quote(username))
            append(", realm=").append(quote(challenge.realm))
            append(", nonce=").append(quote(challenge.nonce))
            append(", uri=").append(quote(uri))
            append(", response=").append(quote(response))
            append(", algorithm=MD5, qop=auth, nc=").append(nc)
            append(", cnonce=").append(quote(cnonce))
            challenge.opaque?.let { append(", opaque=").append(quote(it)) }
        }
    }

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }

    private fun quote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun parseParameters(input: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var index = 0
        while (index < input.length) {
            while (index < input.length && input[index].isWhitespace()) index++
            val start = index
            while (index < input.length && (input[index].isLetterOrDigit() || input[index] == '-' || input[index] == '_')) index++
            require(index > start) { "Invalid Digest parameter" }
            val name = input.substring(start, index).lowercase(Locale.ROOT)
            while (index < input.length && input[index].isWhitespace()) index++
            require(index < input.length && input[index++] == '=') { "Invalid Digest parameter" }
            while (index < input.length && input[index].isWhitespace()) index++
            require(index < input.length) { "Missing Digest parameter value" }
            val value = if (input[index] == '"') {
                index++
                val buffer = StringBuilder()
                var closed = false
                while (index < input.length) {
                    val char = input[index++]
                    when (char) {
                        '\\' -> {
                            require(index < input.length) { "Invalid Digest escape" }
                            buffer.append(input[index++])
                        }
                        '"' -> { closed = true; break }
                        else -> buffer.append(char)
                    }
                }
                require(closed) { "Unterminated Digest value" }
                buffer.toString()
            } else {
                val valueStart = index
                while (index < input.length && input[index] != ',' && !input[index].isWhitespace()) index++
                require(index > valueStart) { "Missing Digest parameter value" }
                input.substring(valueStart, index)
            }
            require(value.none { it == '\r' || it == '\n' || it == '\u0000' }) { "Invalid Digest value" }
            require(result.put(name, value) == null) { "Duplicate Digest parameter" }
            while (index < input.length && input[index].isWhitespace()) index++
            if (index < input.length) {
                require(input[index++] == ',') { "Invalid Digest separator" }
                require(index < input.length && input.substring(index).isNotBlank()) { "Trailing Digest separator" }
            }
        }
        return result
    }
}
