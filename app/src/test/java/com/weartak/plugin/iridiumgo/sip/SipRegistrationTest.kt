package com.weartak.plugin.iridiumgo.sip

import org.junit.Assert.*
import org.junit.Test

class SipRegistrationTest {
    private fun registration() = SipRegistration(
        username = "test user",
        registrar = "iridiumgo.lan",
        localAddress = "192.0.2.10",
        localPort = 42300,
        randomToken = sequenceOf("tag1", "call1", "branch1", "cnonce1", "branch2").iterator()::next,
    )

    private fun response(request: String, status: Int, extra: String = ""): ByteArray {
        fun header(name: String) = request.lineSequence().first { it.startsWith("$name:") }.trim()
        return (
            "SIP/2.0 $status Test\r\n" +
                header("Via") + "\r\n" + header("Call-ID") + "\r\n" + header("CSeq") + "\r\n" +
                extra + "Content-Length: 0\r\n\r\n"
            ).toByteArray()
    }

    @Test fun registrationFollowsDigestChallengeAndMatchesTransactions() {
        val registration = registration()
        val initial = registration.start()
        assertTrue(initial.startsWith("REGISTER sip:iridiumgo.lan SIP/2.0\r\n"))
        assertTrue(initial.contains("From: <sip:test%20user@iridiumgo.lan>;tag=tag1"))
        assertTrue(initial.contains("Contact: <sip:test%20user@192.0.2.10:42300;transport=udp>;expires=60"))
        assertFalse(initial.contains("Authorization:"))
        val challenge = """WWW-Authenticate: Digest realm="test", nonce="fresh", algorithm=MD5, qop="auth", opaque="opaque""""
        val next = registration.receive(response(initial, 401, "$challenge\r\n"), "password")
        assertTrue(next is SipRegistration.Outcome.Send)
        val authenticated = (next as SipRegistration.Outcome.Send).request
        assertTrue(authenticated.contains("CSeq: 2 REGISTER\r\n"))
        assertTrue(authenticated.contains("""Authorization: Digest username="test user""""))
        assertTrue(authenticated.contains("""nonce="fresh""""))
        assertFalse(authenticated.contains("password"))
        assertSame(SipRegistration.Outcome.Ignored, registration.receive(response(initial, 200), "password"))
        assertSame(SipRegistration.Outcome.Registered, registration.receive(response(authenticated, 200), "password"))
        assertThrows(IllegalStateException::class.java) { registration.receive(response(authenticated, 200), "password") }
    }

    @Test fun ignoresUnrelatedAndProvisionalResponses() {
        val registration = registration()
        val request = registration.start()
        val wrongBranch = response(request, 200).toString(Charsets.UTF_8)
            .replace("branch=z9hG4bK-branch1", "branch=z9hG4bK-other").toByteArray()
        assertSame(SipRegistration.Outcome.Ignored, registration.receive(wrongBranch, "password"))
        assertSame(SipRegistration.Outcome.Ignored, registration.receive(response(request, 100), "password"))
        val rejected = registration.receive(response(request, 403), "password")
        assertEquals(403, (rejected as SipRegistration.Outcome.Failed).status)
    }

    @Test fun rejectsMalformedResponsesAndChallenges() {
        val registration = registration()
        val request = registration.start()
        assertThrows(IllegalArgumentException::class.java) { registration.receive("not SIP".toByteArray(), "password") }
        assertThrows(IllegalArgumentException::class.java) {
            registration.receive(response(request, 401, "WWW-Authenticate: Digest realm=\"r\"\r\n"), "password")
        }
        assertThrows(IllegalArgumentException::class.java) {
            registration.receive(response(request, 401, "WWW-Authenticate: Basic realm=\"r\"\r\n"), "password")
        }
    }

    @Test fun rejectsUnsafeAddressesAndUsername() {
        fun make(username: String, host: String, ip: String) =
            SipRegistration(username, host, ip, 5060) { "safe" }
        assertThrows(IllegalArgumentException::class.java) { make("bad\r\nInjected: yes", "host", "192.0.2.10") }
        assertThrows(IllegalArgumentException::class.java) { make("user", "host\r\nbad", "192.0.2.10") }
        assertThrows(IllegalArgumentException::class.java) { make("user", "host", "999.0.0.1") }
    }
}
