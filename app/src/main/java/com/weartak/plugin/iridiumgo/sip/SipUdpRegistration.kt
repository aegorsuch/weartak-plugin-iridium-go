package com.weartak.plugin.iridiumgo.sip

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * One bounded registration exchange. The caller owns the socket and must bind it to the
 * explicitly selected Wi-Fi network before calling this method.
 */
internal object SipUdpRegistration {
    class Rejected(val status: Int) : Exception("SIP registration rejected: $status")

    fun register(
        socket: DatagramSocket,
        endpoint: InetSocketAddress,
        transaction: SipRegistration,
        password: String,
        timeoutMillis: Long = 32_000,
        initialRetryMillis: Long = 500,
    ) {
        require(!socket.isClosed && socket.isBound && !socket.isConnected) { "A bound, unconnected socket is required" }
        require(endpoint.address is Inet4Address && !endpoint.address.isAnyLocalAddress &&
            !endpoint.address.isMulticastAddress && endpoint.port in 1..65535) { "Invalid device endpoint" }
        require(timeoutMillis in 1..60_000 && initialRetryMillis in 1..4_000) { "Invalid SIP timeout" }
        val previousTimeout = socket.soTimeout
        socket.connect(endpoint)
        try {
            require(transaction.matchesLocalEndpoint(socket.localAddress.hostAddress.orEmpty(), socket.localPort)) {
                "Registration address does not match the selected socket"
            }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
            var delay = initialRetryMillis
            var request = transaction.start().toByteArray(Charsets.UTF_8)
            socket.send(DatagramPacket(request, request.size))
            var nextRetry = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delay)
            val buffer = ByteArray(8193)
            while (true) {
                val now = System.nanoTime()
                if (now >= deadline) throw SocketTimeoutException("SIP registration timed out")
                if (now >= nextRetry) {
                    socket.send(DatagramPacket(request, request.size))
                    delay = min(delay * 2, 4_000)
                    nextRetry = now + TimeUnit.MILLISECONDS.toNanos(delay)
                    continue
                }
                val wait = min(deadline - now, nextRetry - now)
                socket.soTimeout = maxOf(1, TimeUnit.NANOSECONDS.toMillis(wait).toInt())
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                require(packet.length <= 8192) { "SIP response is too large" }
                when (val outcome = transaction.receive(packet.data.copyOfRange(packet.offset, packet.offset + packet.length), password)) {
                    SipRegistration.Outcome.Ignored -> Unit
                    SipRegistration.Outcome.Registered -> return
                    is SipRegistration.Outcome.Failed -> throw Rejected(outcome.status)
                    is SipRegistration.Outcome.Send -> {
                        request = outcome.request.toByteArray(Charsets.UTF_8)
                        socket.send(DatagramPacket(request, request.size))
                        delay = initialRetryMillis
                        nextRetry = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delay)
                    }
                }
            }
        } finally {
            socket.soTimeout = previousTimeout
        }
    }
}
