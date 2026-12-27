package com.shilapi.xcertplay.network

import com.shilapi.xcertplay.airplay.AirPlayListenerIdentity
import java.io.Closeable
import java.net.BindException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.SocketException
import org.junit.Test

class AirPlayPartialBindingTest {
    private val v4 = InetAddress.getByAddress(byteArrayOf(10, 0, 0, 1))
    private fun scoped(index: Int) = Inet6Address.getByAddress(null, ByteArray(16).apply {
        this[0] = -2
        this[1] = -128
        this[15] = 1
    }, index)
    private val v6 = scoped(7)
    private val both = listOf(v4, v6)
    private val owner = AirPlayListenerIdentity(1)
    private class Fake : Closeable {
        var closes = 0
        override fun close() { closes++ }
    }

    private val made = mutableListOf<Fake>()
    private fun attempt(
        addresses: List<InetAddress>,
        fallback: (Int, Int) -> Unit = { _, _ -> },
        rule: (InetAddress, Int) -> Unit = { _, _ -> },
    ): ServedAirPlay {
        try {
            val listeners = AirPlayPortSelector.bindSelected(addresses, 7000,
                AirPlayPortSelector.FALLBACK_PORTS, fallback, { Fake().also { made.add(it) } },
            ) { _, address, port ->
                rule(address, port)
                if (port == 0) 49000 else port
            }
            check(listeners.all { it.socket.closes == 0 })
            return ServedAirPlay(owner, listeners)
                .also { listeners.forEach { it.socket.close() } }
        } finally {
            check(made.all { it.closes == 1 })
        }
    }

    @Test fun onlyBoundAddressesCanBePublishedInEitherOrder() {
        for (order in listOf(both, both.reversed())) for (bad in both) {
            val good = order.single { it != bad }
            val served = attempt(order) { a, _ ->
                if (a == bad) throw BindException("bind failed: EADDRNOTAVAIL (Cannot assign requested address)")
            }
            check(served.primary === good && served.additional.isEmpty() && served.port == 7000)
            check(served.iapAddress == requireNotNull(good.hostAddress).substringBefore('%'))
            check(served.ownedBy(owner) && !served.ownedBy(AirPlayListenerIdentity(1)))
        }
    }

    @Test fun commonPortAndSingles() {
        for (order in listOf(both, both.reversed(), listOf(v4), listOf(v6))) {
            val served = attempt(order)
            check(served.primary === order.first() && served.additional == order.drop(1))
        }
        val busy = attempt(both) { a, p -> if (a == v6 && p == 7000) throw BindException("EADDRINUSE") }
        check(busy.port == 7001 && busy.additional.single() === v6)
        val ephemeral = attempt(both) { _, p -> if (p in 7000..7010) throw BindException() }
        check(ephemeral.port == 49000 && ephemeral.additional.single() === v6)
    }

    @Test fun exactScopeAndSelectedNetworkOnly() {
        val other = scoped(8)
        val foreign = InetAddress.getByAddress(byteArrayOf(10, 0, 1, 1))
        val selected = HotspotAddressPolicy.listenerAddresses(
            both, listOf(other, foreign, v6, v4), 7, "IPv6",
        )
        check(selected.first() === v6 && selected.drop(1) == listOf(v4))
        check(HotspotAddressPolicy.listenerAddresses(both, listOf(other, foreign), 8, null).isEmpty())
        check(HotspotAddressPolicy.listenerAddresses(both, listOf(other, v4), 7, "IPv6") == listOf(v4))
        check(HotspotAddressPolicy.listenerAddresses(both, listOf(v6), 7, "IPv4").single() === v6)
        val result = attempt(listOf(other, v6)) { a, _ ->
            if (a === other) throw SocketException("bind failed: EAFNOSUPPORT")
        }
        check(result.primary === v6)
        for (bad in listOf(scoped(0), InetAddress.getByAddress(ByteArray(4)))) {
            check(runCatching { attempt(listOf(bad)) }.exceptionOrNull() is IllegalArgumentException)
        }
    }

    @Test fun noPartialPublicationOnUnknownFailuresOrExhaustion() {
        for (error in listOf(SocketException("EINVAL"), SecurityException(), SocketException("mentions EADDRNOTAVAIL"))) {
            check(runCatching { attempt(both) { a, _ -> if (a == v6) throw error } }.exceptionOrNull() === error)
        }
        val unavailable = runCatching { attempt(both) { _, _ -> throw BindException("EADDRNOTAVAIL") } }
        check(unavailable.exceptionOrNull() is BindException)
        check(unavailable.exceptionOrNull() !is WirelessStartupException)
        check(runCatching { attempt(both) { a, _ -> if (a == v6) throw BindException("EACCES") } }.isFailure)
        val before = made.size
        check(runCatching { attempt(both) { a, _ -> if (a == v6) throw BindException() } }.isFailure)
        check(made.size - before == 30)
        check(runCatching {
            attempt(both, { _, _ -> error("callback") }) { _, port -> if (port == 7000) throw BindException() }
        }.exceptionOrNull()?.message == "callback")
    }
}
