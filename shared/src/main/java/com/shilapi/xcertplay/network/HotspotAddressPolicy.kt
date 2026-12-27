package com.shilapi.xcertplay.network

import com.shilapi.xcertplay.airplay.AirPlayListenerIdentity
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

internal object HotspotAddressPolicy {
    const val FAMILY_IPV4 = "IPv4"
    const val FAMILY_IPV6 = "IPv6"

    fun parseFamily(raw: String?): String? = when (raw) {
        FAMILY_IPV4 -> FAMILY_IPV4
        FAMILY_IPV6 -> FAMILY_IPV6
        else -> null
    }

    fun flipFamily(family: String): String = if (family == FAMILY_IPV6) FAMILY_IPV4 else FAMILY_IPV6

    fun select(addresses: List<InetAddress>): InetAddress? {
        var linkLocal: InetAddress? = null
        for (address in addresses) {
            if (address is Inet4Address && usable(address)) {
                return address
            }
            if (address is Inet6Address && address.isLinkLocalAddress && linkLocal == null) {
                linkLocal = address
            }
        }
        return linkLocal
    }

    fun select(addresses: List<InetAddress>, preferredFamily: String?): InetAddress? {
        if (preferredFamily != FAMILY_IPV6) {
            return select(addresses)
        }
        for (address in addresses) {
            if (address is Inet6Address && address.isLinkLocalAddress) {
                return address
            }
        }
        return select(addresses)
    }

    fun alternateFamilyCandidate(addresses: List<InetAddress>, published: InetAddress): InetAddress? {
        val publishedIsIpv6 = published is Inet6Address
        var linkLocal: InetAddress? = null
        for (address in addresses) {
            if (address is Inet4Address && usable(address) && publishedIsIpv6) {
                return address
            }
            if (address is Inet6Address && address.isLinkLocalAddress && !publishedIsIpv6 && linkLocal == null) {
                linkLocal = address
            }
        }
        return if (publishedIsIpv6) null else linkLocal
    }

    // Inet6Address.equals ignores the zone, which is part of a link-local listener's identity.
    private fun key(address: InetAddress) = address to (address as? Inet6Address)?.scopeId

    /** Only a named manager selection is authoritative. A failed scan is not a live alternate. */
    fun sampleSelected(
        name: String?,
        snapshot: List<InetAddress>,
        startup: Boolean,
        scan: (String) -> Pair<Int, List<InetAddress>>?,
    ): List<InetAddress> {
        if (name.isNullOrBlank()) return emptyList()
        val selected = snapshot.filter {
            (it is Inet4Address && usable(it)) ||
                (it is Inet6Address && it.isLinkLocalAddress && it.scopeId > 0)
        }
        if (selected.isEmpty()) return emptyList()
        val live = try {
            scan(name)
        } catch (_: java.net.SocketException) {
            null
        } catch (_: SecurityException) {
            null
        }
        if (live == null) return if (startup) selected else emptyList()
        val (index, addresses) = live
        if (addresses.isEmpty()) return if (startup) selected.filter {
            it !is Inet6Address || it.scopeId == index
        } else emptyList()
        val present = selected.filter { candidate ->
            (candidate !is Inet6Address || candidate.scopeId == index) &&
                addresses.any { key(it) == key(candidate) }
        }
        if (present.isEmpty()) return emptyList()
        // Permit a late family only on the same link, never another address of a selected family.
        val late = alternateFamilyCandidate(addresses.filter {
            it !is Inet6Address || (index > 0 && it.scopeId == index)
        }, present.first())
        return if (late != null && selected.none { it.javaClass == late.javaClass }) present + late else present
    }

    fun listeners(
        candidates: List<InetAddress>,
        snapshot: List<InetAddress>,
        preferredFamily: String?,
    ): List<InetAddress> {
        val primary = select(candidates, preferredFamily) ?: return emptyList()
        return listOf(primary) + candidates.filter { address ->
            key(address) != key(primary) && snapshot.any { key(it) == key(address) }
        }
    }

    private fun usable(address: InetAddress): Boolean =
        !address.isLoopbackAddress && !address.isAnyLocalAddress && !address.isLinkLocalAddress &&
            !address.isMulticastAddress
}

/** Created only after binding. iAP2 carries one unzoned literal, Bonjour keeps the local zone. */
internal class ServedAirPlay(
    private val owner: AirPlayListenerIdentity,
    bindings: List<AirPlayPortSelector.Bound<*>>,
) {
    val primary = bindings.first().address
    val port = bindings.first().port
    val additional = bindings.drop(1).map { it.address }
    val iapAddress = requireNotNull(primary.hostAddress).substringBefore('%')
    fun current(active: Boolean, listener: AirPlayListenerIdentity) = takeIf { active && owner === listener }
}
