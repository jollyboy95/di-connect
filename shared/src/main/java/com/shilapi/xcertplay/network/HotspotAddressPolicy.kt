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

    /** Intersect the manager's selection with the current interface, including the IPv6 zone. */
    fun listenerAddresses(
        selected: List<InetAddress>,
        current: List<InetAddress>,
        interfaceIndex: Int,
        preferredFamily: String?,
    ): List<InetAddress> {
        val eligible = selected.filter { address ->
            when (address) {
                is Inet4Address -> usable(address) && address in current
                is Inet6Address -> address.isLinkLocalAddress && interfaceIndex > 0 &&
                    address.scopeId == interfaceIndex && current.any {
                        it is Inet6Address && it == address && it.scopeId == interfaceIndex
                    }
                else -> false
            }
        }
        val primary = select(eligible, preferredFamily) ?: return emptyList()
        return listOf(primary) + eligible.filter { it != primary }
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
    fun ownedBy(listener: AirPlayListenerIdentity) = owner === listener
}
