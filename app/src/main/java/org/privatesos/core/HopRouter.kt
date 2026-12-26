package org.privatesos.core

import java.util.LinkedHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** One-hop transport contract. Adapters preserve supplied packet bytes. */
interface HopTransport {
    val id: String
    val isActive: Boolean
    fun send(packet: ByteArray)
}

/** Transport-independent forwarding and bounded cross-transport deduplication. */
class HopRouter(
    private val deliverLocally: (PmPacket) -> Unit,
    private val dedupCapacity: Int = 512
) {
    init { require(dedupCapacity > 0) }

    private val transports = CopyOnWriteArrayList<HopTransport>()
    private val seen = object : LinkedHashMap<Long, Unit>(dedupCapacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Unit>?): Boolean = size > dedupCapacity
    }
    private val seenLock = Any()

    fun addTransport(transport: HopTransport) {
        require(transport.id.isNotBlank())
        transports.removeAll { it.id == transport.id }
        transports.add(transport)
    }

    fun removeTransport(id: String) { transports.removeAll { it.id == id } }

    /** Raw ingress. Returns false for malformed or duplicate frames. */
    fun onRawPacketReceived(raw: ByteArray, ingressTransportId: String): Boolean {
        val packet = try { PmPacket.decode(raw) } catch (_: IllegalArgumentException) { return false }
        if (!remember(packet.packetId)) return false
        deliverLocally(packet)
        if (packet.ttl > 1 && packet.hopCount < 255) {
            val forwarded = packet.forwarded().encode()
            transports.filter { it.isActive && it.id != ingressTransportId }
                .forEach { it.send(forwarded.copyOf()) }
        }
        return true
    }

    /** Marks locally originated IDs before transmission to suppress reflected duplicates. */
    fun sendOriginal(raw: ByteArray): Boolean {
        val packet = try { PmPacket.decode(raw) } catch (_: IllegalArgumentException) { return false }
        if (!remember(packet.packetId)) return false
        transports.filter { it.isActive }.forEach { it.send(raw.copyOf()) }
        return true
    }

    private fun remember(id: Long): Boolean = synchronized(seenLock) {
        if (seen.containsKey(id)) false else { seen[id] = Unit; true }
    }
}
