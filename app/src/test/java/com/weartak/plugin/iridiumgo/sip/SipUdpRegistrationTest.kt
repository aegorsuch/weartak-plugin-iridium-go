package com.weartak.plugin.iridiumgo.sip

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.*
import org.junit.Test

class SipUdpRegistrationTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    @Test fun retransmitsThenCompletesDigestRegistration() {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
            DatagramSocket(InetSocketAddress(loopback, 0)).use { client ->
                server.soTimeout = 3_000
                val error = AtomicReference<Throwable?>()
                val serverThread = Thread {
                    try {
                        fun receive(): Pair<DatagramPacket, String> {
                            val packet = DatagramPacket(ByteArray(8192), 8192)
                            server.receive(packet)
                            return packet to String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                        }
                        fun reply(packet: DatagramPacket, request: String, status: Int, extra: String = "") {
                            fun header(name: String) = request.lineSequence().first { it.startsWith("$name:") }.trim()
                            val response = (
                                "SIP/2.0 $status Test\r\n" + header("Via") + "\r\n" +
                                    header("Call-ID") + "\r\n" + header("CSeq") + "\r\n" +
                                    extra + "Content-Length: 0\r\n\r\n"
                                ).toByteArray()
                            server.send(DatagramPacket(response, response.size, packet.socketAddress))
                        }
                        val (_, first) = receive()
                        val (retryPacket, retry) = receive()
                        check(first == retry) { "Retransmission changed request" }
                        reply(retryPacket, retry, 401,
                            "WWW-Authenticate: Digest realm=\"test\", nonce=\"fresh\", algorithm=MD5, qop=\"auth\"\r\n")
                        val (authenticatedPacket, authenticated) = receive()
                        check(authenticated.contains("Authorization: Digest ")) { "Missing Digest authorization" }
                        reply(authenticatedPacket, authenticated, 200)
                    } catch (failure: Throwable) {
                        error.set(failure)
                    }
                }
                serverThread.start()
                try {
                    val transaction = SipRegistration("user", "iridiumgo.lan", "127.0.0.1", client.localPort)
                    SipUdpRegistration.register(client, server.localSocketAddress as InetSocketAddress,
                        transaction, "password", timeoutMillis = 3_000, initialRetryMillis = 100)
                } finally {
                    serverThread.join(4_000)
                }
                assertFalse("Fake SIP server did not finish", serverThread.isAlive)
                error.get()?.let { throw AssertionError("Fake SIP server failed", it) }
            }
        }
    }

    @Test fun timeoutIsReportedAndWrongLocalAddressIsRejected() {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
            DatagramSocket(InetSocketAddress(loopback, 0)).use { client ->
                val transaction = SipRegistration("user", "iridiumgo.lan", "127.0.0.1", client.localPort)
                assertThrows(SocketTimeoutException::class.java) {
                    SipUdpRegistration.register(client, server.localSocketAddress as InetSocketAddress,
                        transaction, "password", timeoutMillis = 250, initialRetryMillis = 50)
                }
            }
            DatagramSocket(InetSocketAddress(loopback, 0)).use { client ->
                val transaction = SipRegistration("user", "iridiumgo.lan", "192.0.2.10", client.localPort)
                assertThrows(IllegalArgumentException::class.java) {
                    SipUdpRegistration.register(client, server.localSocketAddress as InetSocketAddress,
                        transaction, "password", timeoutMillis = 250, initialRetryMillis = 50)
                }
            }
        }
    }
}
