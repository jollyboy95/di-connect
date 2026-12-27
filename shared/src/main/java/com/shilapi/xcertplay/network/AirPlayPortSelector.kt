package com.shilapi.xcertplay.network

import android.system.ErrnoException
import android.system.OsConstants
import java.io.Closeable
import java.net.BindException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketException

/**
 * Binds the AirPlay control listener, falling back when the preferred port is already taken.
 *
 * Some head units ship a factory CarPlay daemon that permanently listens on the default AirPlay
 * port (7000) on every interface, so binding DiPlay's listener fails with EADDRINUSE. The bound
 * port is advertised to the iPhone through Bonjour and iAP2, so any free port works.
 */
object AirPlayPortSelector {
    /** Ports tried, in order, after the preferred port; an ephemeral port is the last resort. */
    val FALLBACK_PORTS: IntRange = 7001..7010

    /** Specific per-family listeners avoid relying on a platform's IPV6_V6ONLY default. */
    fun bindAll(
        addresses: List<InetAddress>,
        preferredPort: Int,
        fallbackPorts: Iterable<Int> = FALLBACK_PORTS,
        onFallback: (Int, Int) -> Unit = { _, _ -> },
    ): List<ServerSocket> = bindListeners(addresses, preferredPort, fallbackPorts, onFallback).map { it.socket }

    internal class Bound<S>(val address: InetAddress, val port: Int, val socket: S)

    internal fun bindListeners(
        addresses: List<InetAddress>,
        preferredPort: Int,
        fallbackPorts: Iterable<Int> = FALLBACK_PORTS,
        onFallback: (Int, Int) -> Unit,
    ) = bindSelected(addresses, preferredPort, fallbackPorts, onFallback, ::ServerSocket) { server, address, port ->
        server.bind(InetSocketAddress(address, port))
        server.localPort
    }

    // Independent implementation of the partial listener recovery described in
    // https://github.com/shihabal3amri/DiPlay/pull/1361 (GPL-3.0).
    internal fun <S : Closeable> bindSelected(
        addresses: List<InetAddress>,
        preferredPort: Int,
        fallbackPorts: Iterable<Int>,
        onFallback: (Int, Int) -> Unit,
        create: () -> S,
        bind: (S, InetAddress, Int) -> Int,
    ): List<Bound<S>> {
        require(addresses.isNotEmpty() && addresses.none {
            it.isAnyLocalAddress || (it is Inet6Address && it.isLinkLocalAddress && it.scopeId <= 0)
        })
        val selected = addresses.distinctBy { it to (it as? Inet6Address)?.scopeId }
        val candidates = listOf(preferredPort) + fallbackPorts.filter { it != preferredPort } + List(4) { 0 }
        ports@ for (candidate in candidates) {
            val servers = mutableListOf<Bound<S>>()
            var unavailable: SocketException? = null
            try {
                for (address in selected) {
                    val socket = create()
                    val requested = servers.firstOrNull()?.port ?: candidate
                    try {
                        val port = bind(socket, address, requested)
                        check(port in 1..65535 && (requested == 0 || requested == port))
                        servers.add(Bound(address, port, socket))
                    } catch (error: Throwable) {
                        closeAfterFailure(socket, error)
                        if (error !is SocketException) throw error
                        when (bindErrno(error)) {
                            "EADDRNOTAVAIL", "EAFNOSUPPORT" -> unavailable = error
                            "EADDRINUSE" -> {
                                servers.forEach { closeAfterFailure(it.socket, error) }
                                continue@ports
                            }
                            else -> throw error
                        }
                    }
                }
                if (servers.isEmpty()) throw checkNotNull(unavailable)
                val port = servers.first().port
                if (preferredPort != 0 && port != preferredPort) onFallback(preferredPort, port)
                return servers
            } catch (error: Throwable) {
                servers.forEach { closeAfterFailure(it.socket, error) }
                throw error
            }
        }
        throw BindException("No common AirPlay port available for the selected interface addresses")
    }

    private fun bindErrno(error: SocketException): String? {
        val cause = error.cause
        if (cause is ErrnoException) {
            return when (cause.errno) {
                OsConstants.EADDRNOTAVAIL -> "EADDRNOTAVAIL"
                OsConstants.EAFNOSUPPORT -> "EAFNOSUPPORT"
                OsConstants.EADDRINUSE -> "EADDRINUSE"
                else -> null
            }
        }
        // Some libcore versions retain only the symbolic errno in the bind message.
        // An opaque BindException can retry the whole port, never drop an address.
        if (cause != null) return null
        val symbol = bindMessage.matchEntire(error.message.orEmpty())?.groupValues?.get(1)
        return symbol ?: if (error is BindException) "EADDRINUSE" else null
    }

    private val bindMessage = Regex("""(?:bind failed: )?(E[A-Z0-9]+)(?: \([^()]*\))?""")

    fun bind(
        address: InetAddress,
        preferredPort: Int,
        fallbackPorts: Iterable<Int> = FALLBACK_PORTS,
        onFallback: (busyPort: Int, boundPort: Int) -> Unit = { _, _ -> },
    ): ServerSocket {
        tryBind(address, preferredPort)?.let { return it }
        for (port in fallbackPorts) {
            if (port == preferredPort) continue
            tryBind(address, port)?.let { server ->
                return reportFallback(server, preferredPort, onFallback)
            }
        }
        return reportFallback(bindPort(address, 0), preferredPort, onFallback)
    }

    private fun tryBind(address: InetAddress, port: Int): ServerSocket? = try {
        bindPort(address, port)
    } catch (_: BindException) {
        null
    }

    private fun bindPort(address: InetAddress, port: Int): ServerSocket {
        val server = ServerSocket()
        return try {
            server.bind(InetSocketAddress(address, port))
            server
        } catch (error: Throwable) {
            closeAfterFailure(server, error)
            throw error
        }
    }

    private fun reportFallback(
        server: ServerSocket,
        preferredPort: Int,
        onFallback: (Int, Int) -> Unit,
    ): ServerSocket = try {
        onFallback(preferredPort, server.localPort)
        server
    } catch (error: Throwable) {
        // Ownership transfers to the caller only after notification succeeds.
        closeAfterFailure(server, error)
        throw error
    }

    private fun closeAfterFailure(server: Closeable, error: Throwable) {
        try {
            server.close()
        } catch (closeError: Throwable) {
            error.addSuppressed(closeError)
        }
    }
}
