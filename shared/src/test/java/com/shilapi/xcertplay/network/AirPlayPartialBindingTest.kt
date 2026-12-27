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
            check(served.current(true, owner) === served && served.current(true, AirPlayListenerIdentity(1)) == null)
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
        fun select(snapshot: List<InetAddress>, live: List<InetAddress>, index: Int, family: String?) =
            HotspotAddressPolicy.listeners(
                HotspotAddressPolicy.sampleSelected("wifi7", snapshot, true) { index to live }, snapshot, family,
            )
        val selected = select(
            both, listOf(other, foreign, v6, v4), 7, "IPv6",
        )
        check(selected.first() === v6 && selected.drop(1) == listOf(v4))
        check(select(both, listOf(other, foreign), 8, null).isEmpty())
        check(select(both, listOf(other, v4), 7, "IPv6") == listOf(v4))
        check(select(both, listOf(v6), 7, "IPv4").single() === v6)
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
        val unrelated = BindException("EADDRNOTAVAIL").apply { initCause(SecurityException()) }
        val rejected = runCatching { attempt(both) { a, _ -> if (a == v6) throw unrelated } }
        check(rejected.exceptionOrNull() === unrelated)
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

    @Test fun failedScanUsesOnlyNamedManagerSnapshotDuringStartup() {
        fun sample(name: String?, startup: Boolean = true, fail: Boolean = false) =
            HotspotAddressPolicy.sampleSelected(name, both, startup) {
                check(it == "wifi7")
                if (fail) throw SocketException("transient")
                null
            }
        check(sample(null).isEmpty() && sample("").isEmpty())
        check(sample("wifi7") == both && sample("wifi7", fail = true) == both)
        check(sample("wifi7", startup = false, fail = true).isEmpty())
        check(HotspotAddressPolicy.sampleSelected("wifi7", both, true) {
            7 to emptyList()
        } == both)
        check(HotspotAddressPolicy.sampleSelected("wifi7", both, true) {
            8 to emptyList()
        } == listOf(v4))
    }

    @Test fun latePreferenceRequiresTheSelectedLinkAndScope() {
        val foreign = InetAddress.getByAddress(byteArrayOf(10, 0, 1, 1))
        fun sample(live: List<InetAddress>) =
            HotspotAddressPolicy.sampleSelected("wifi7", listOf(v4), true) { name ->
                check(name == "wifi7")
                7 to live
            }
        check(sample(listOf(foreign, v6)).isEmpty())
        check(sample(listOf(foreign, v4, scoped(8))) == listOf(v4))
        var time = 0L
        val recovery = HotspotAddressRecovery(
            sample = { sample(listOf(foreign, v4, v6)) },
            cancelled = { false }, pause = { time += it }, nowMillis = { time },
        )
        val candidates = recovery.awaitCandidates(sample(listOf(v4)), "IPv6")
        check(time == WirelessStartupPolicy.INTERFACE_POLL_MILLIS)
        check(HotspotAddressPolicy.listeners(candidates, listOf(v4), "IPv6") == listOf(v6, v4))
        check(HotspotAddressPolicy.listeners(candidates, listOf(v4), null) == listOf(v4))
    }

    @Test fun retiredAttachmentCannotSupplyEitherAdvertisement() {
        val first = attempt(both)
        check(first.current(true, owner) === first)
        check(first.current(false, owner) == null)
        val successor = AirPlayListenerIdentity(1)
        check(first.current(true, successor) == null)
        val second = ServedAirPlay(successor, listOf(AirPlayPortSelector.Bound(v6, 7001, Fake())))
        check(second.current(true, owner) == null)
        check(second.current(true, successor) === second && second.port == 7001)
    }
}
