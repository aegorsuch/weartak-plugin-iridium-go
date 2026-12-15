package com.weartak.plugin.iridiumgo.sip

import org.junit.Assert.*
import org.junit.Test

class SipDigestTest {
    @Test fun computesRfcDigestAuthExample() {
        val challenge = SipDigest.Challenge.parse(
            """Digest realm="testrealm@host.com", qop="auth,auth-int", nonce="dcd98b7102dd2f0e8b11d0f600bfb0c093", opaque="5ccc069c403ebaf9f0171e9517f40e41"""",
        )
        val header = SipDigest.authorization(
            challenge, "Mufasa", "Circle Of Life", "GET", "/dir/index.html", 1, "0a4f113b",
        )
        assertTrue(header.contains("""response="6629fae49393a05397450978507c4ef1""""))
        assertTrue(header.contains("qop=auth, nc=00000001"))
        assertTrue(header.contains("""opaque="5ccc069c403ebaf9f0171e9517f40e41""""))
    }

    @Test fun parsesQuotedCommasAndEscapesWithoutBreakingAuthorization() {
        val challenge = SipDigest.Challenge.parse(
            """dIgEsT realm="go,device", nonce="a\"b", qop="auth", algorithm=MD5""",
        )
        val header = SipDigest.authorization(challenge, "user", "password", "REGISTER", "sip:iridiumgo.lan", 2, "c1")
        assertTrue(header.contains("""realm="go,device""""))
        assertTrue(header.contains("""nonce="a\"b""""))
        assertTrue(header.contains("nc=00000002"))
    }

    @Test fun rejectsUnsupportedAndAmbiguousChallenges() {
        for (header in listOf(
            """Digest realm="r", nonce="n", qop="auth", algorithm=SHA-256""",
            """Digest realm="r", nonce="n", qop="auth-int"""",
            """Digest realm="r", nonce="n", nonce="other", qop="auth"""",
            """Digest realm="r", nonce="n", qop="auth",""",
            "Digest realm=\"r\", nonce=\"n\", qop=\"auth\"\r\nX-Injection: bad",
        )) {
            assertThrows(IllegalArgumentException::class.java) { SipDigest.Challenge.parse(header) }
        }
    }

    @Test fun rejectsHeaderInjectionAndInvalidNonceCount() {
        val challenge = SipDigest.Challenge.parse("""Digest realm="r", nonce="n", qop="auth"""")
        assertThrows(IllegalArgumentException::class.java) {
            SipDigest.authorization(challenge, "user\r\nHeader: injected", "p", "REGISTER", "sip:host", 1, "c")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SipDigest.authorization(challenge, "user", "p", "REGISTER", "sip:host", 0, "c")
        }
    }
}
