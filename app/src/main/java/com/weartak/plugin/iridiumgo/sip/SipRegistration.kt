package com.weartak.plugin.iridiumgo.sip

import java.security.SecureRandom
import java.util.Locale

/**
 * Registration transaction logic only; no socket, credential storage, or automatic reconnect.
 * The transport must accept responses only from the selected device endpoint.
 */
internal class SipRegistration(
    username: String,
    private val registrar: String,
    private val localAddress: String,
    private val localPort: Int,
    private val randomToken: () -> String = ::secureToken,
) {
    private val user = encodeUser(username)
    private val uri = "sip:$registrar"
    private val fromTag = token()
    private val callId = "${token()}@$localAddress"
    private var branch = ""
    private var sequence = 0
    private var challenged = false
    private var finished = false
    private val username = username

    init {
        require(registrar.length <= 253 && HOST.matches(registrar)) { "Invalid registrar host" }
        val octets = localAddress.split('.')
        require(octets.size == 4 && octets.all { part ->
            part.isNotEmpty() && part.length <= 3 && part.all(Char::isDigit) &&
                part.toIntOrNull()?.let { it in 0..255 } == true
        }) { "Expected a local IPv4 address" }
        require(localPort in 1..65535) { "Invalid local port" }
    }

    sealed class Outcome {
        data object Ignored : Outcome()
        class Send(val request: String) : Outcome()
        data object Registered : Outcome()
        class Failed(val status: Int) : Outcome()
    }

    fun start(): String {
        check(sequence == 0 && !finished) { "Registration already started" }
        return request(null)
    }

    fun matchesLocalEndpoint(address: String, port: Int): Boolean =
        address == localAddress && port == localPort

    fun receive(datagram: ByteArray, password: String): Outcome {
        check(sequence > 0 && !finished) { "Registration is not awaiting a response" }
        val response = SipResponse.parse(datagram)
        if (!response.matches(callId, sequence, branch)) return Outcome.Ignored
        if (response.status < 200) return Outcome.Ignored
        if (response.status == 401 && !challenged) {
            val headers = response.headers["www-authenticate"].orEmpty()
                .filter { it.startsWith("Digest ", ignoreCase = true) }
            require(headers.size == 1) { "Expected one Digest challenge" }
            val challenge = SipDigest.Challenge.parse(headers.single())
            challenged = true
            val auth = SipDigest.authorization(
                challenge, username, password, "REGISTER", uri, 1, token(),
            )
            return Outcome.Send(request(auth))
        }
        finished = true
        return if (response.status == 200) Outcome.Registered else Outcome.Failed(response.status)
    }

    private fun request(authorization: String?): String {
        sequence++
        branch = "z9hG4bK-${token()}"
        val address = "sip:$user@$registrar"
        return buildString {
            append("REGISTER $uri SIP/2.0\r\n")
            append("Via: SIP/2.0/UDP $localAddress:$localPort;branch=$branch;rport\r\n")
            append("Max-Forwards: 70\r\n")
            append("From: <$address>;tag=$fromTag\r\n")
            append("To: <$address>\r\n")
            append("Call-ID: $callId\r\n")
            append("CSeq: $sequence REGISTER\r\n")
            append("Contact: <sip:$user@$localAddress:$localPort;transport=udp>;expires=60\r\n")
            if (authorization != null) append("Authorization: $authorization\r\n")
            append("Content-Length: 0\r\n\r\n")
        }
    }

    private fun token(): String = randomToken().also {
        require(TOKEN.matches(it)) { "Invalid generated SIP token" }
    }

    companion object {
        private val HOST = Regex("[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?")
        private val TOKEN = Regex("[A-Za-z0-9._-]{1,128}")
        private val secureRandom = SecureRandom()

        private fun secureToken(): String = ByteArray(16).also(secureRandom::nextBytes)
            .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }

        private fun encodeUser(username: String): String {
            require(username.isNotEmpty() && username.length <= 128) { "Invalid username" }
            require(username.none { it == '\r' || it == '\n' || it == '\u0000' }) { "Invalid username" }
            return buildString {
                for (byte in username.toByteArray(Charsets.UTF_8)) {
                    val value = byte.toInt() and 0xff
                    if (value in 0x41..0x5a || value in 0x61..0x7a || value in 0x30..0x39 ||
                        value in listOf(0x2d, 0x2e, 0x5f, 0x7e)) {
                        append(value.toChar())
                    } else {
                        append("%%%02X".format(Locale.ROOT, value))
                    }
                }
            }
        }
    }
}

private class SipResponse(
    val status: Int,
    val headers: Map<String, List<String>>,
) {
    fun matches(callId: String, sequence: Int, branch: String): Boolean {
        val id = headers["call-id"]?.singleOrNull() ?: return false
        val cseq = headers["cseq"]?.singleOrNull() ?: return false
        val via = headers["via"]?.firstOrNull() ?: return false
        val actualBranch = Regex("(?:^|;)\\s*branch=([^;\\s,]+)", RegexOption.IGNORE_CASE)
            .find(via)?.groupValues?.get(1) ?: return false
        val match = Regex("^\\s*(\\d+)\\s+REGISTER\\s*$", RegexOption.IGNORE_CASE).matchEntire(cseq)
            ?: return false
        return id == callId && match.groupValues[1].toIntOrNull() == sequence && actualBranch == branch
    }

    companion object {
        fun parse(bytes: ByteArray): SipResponse {
            require(bytes.size <= 8192) { "SIP response is too large" }
            val text = bytes.toString(Charsets.UTF_8)
            val end = text.indexOf("\r\n\r\n")
            require(end >= 0) { "Incomplete SIP response" }
            val lines = text.substring(0, end).split("\r\n")
            val status = Regex("^SIP/2\\.0\\s+([1-6]\\d\\d)(?:\\s+[^\\r\\n]*)?$", RegexOption.IGNORE_CASE)
                .matchEntire(lines.firstOrNull().orEmpty())?.groupValues?.get(1)?.toInt()
                ?: throw IllegalArgumentException("Invalid SIP status")
            val headers = mutableMapOf<String, MutableList<String>>()
            for (line in lines.drop(1)) {
                require(line.isNotEmpty() && !line.first().isWhitespace()) { "Invalid SIP header" }
                val separator = line.indexOf(':')
                require(separator > 0) { "Invalid SIP header" }
                var name = line.substring(0, separator).lowercase(Locale.ROOT)
                require(Regex("^[a-z0-9-]+$").matches(name)) { "Invalid SIP header name" }
                name = when (name) { "v" -> "via"; "i" -> "call-id"; else -> name }
                val value = line.substring(separator + 1).trim()
                require(value.none { it == '\r' || it == '\n' || it == '\u0000' }) { "Invalid SIP header value" }
                headers.getOrPut(name) { mutableListOf() }.add(value)
            }
            return SipResponse(status, headers)
        }
    }
}
