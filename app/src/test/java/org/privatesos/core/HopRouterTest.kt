package org.privatesos.core

import org.junit.Assert.*
import org.junit.Test

private class TestTransport(override val id: String, override var isActive: Boolean = true) : HopTransport {
    val frames = mutableListOf<ByteArray>()
    override fun send(packet: ByteArray) { frames += packet.copyOf() }
}

class HopRouterTest {
    private fun packet(id: Long = 0x0102030405060708L, ttl: Int = 4) =
        PmPacket(ttl, 0, PmPacket.TEXT, id, 0, "hello".toByteArray())

    @Test fun exactPreambleAndRoundTrip() {
        val frame = packet().encode()
        assertEquals(16 + 5, frame.size)
        assertEquals(0x50.toByte(), frame[0])
        assertEquals(0x4d.toByte(), frame[1])
        assertEquals(0, frame[13].toInt())
        assertEquals(5, frame[14].toInt())
        assertArrayEquals("hello".toByteArray(), PmPacket.decode(frame).payload)
    }

    @Test fun rejectsMalformedFramesAndUnsupportedTypes() {
        val frame = packet().encode()
        assertThrows(IllegalArgumentException::class.java) { PmPacket.decode(frame.copyOfRange(0, 15)) }
        assertThrows(IllegalArgumentException::class.java) { PmPacket.decode(frame.copyOf().also { it[0] = 0 }) }
        assertThrows(IllegalArgumentException::class.java) { PmPacket.decode(frame.copyOf().also { it[4] = 0x7f }) }
        assertThrows(IllegalArgumentException::class.java) { PmPacket.decode(frame.copyOf().also { it[14] = 99 }) }
        assertThrows(IllegalArgumentException::class.java) { PmPacket.decode(packet(ttl = 0).encode()) }
    }

    @Test fun relaysToEveryActiveNonIngressLinkAndUpdatesHopFields() {
        val ingress = TestTransport("in")
        val wifi = TestTransport("wifi")
        val bluetooth = TestTransport("bluetooth")
        val inactive = TestTransport("inactive", false)
        val delivered = mutableListOf<PmPacket>()
        val router = HopRouter({ delivered += it })
        listOf(ingress, wifi, bluetooth, inactive).forEach(router::addTransport)

        assertTrue(router.onRawPacketReceived(packet().encode(), "in"))
        assertEquals(1, delivered.size)
        assertTrue(ingress.frames.isEmpty())
        assertEquals(1, wifi.frames.size)
        assertEquals(1, bluetooth.frames.size)
        assertTrue(inactive.frames.isEmpty())
        val relayed = PmPacket.decode(wifi.frames.single())
        assertEquals(3, relayed.ttl)
        assertEquals(1, relayed.hopCount)
    }

    @Test fun deduplicatesAcrossTransportsAndDoesNotDeliverTwice() {
        val out = TestTransport("out")
        val delivered = mutableListOf<PmPacket>()
        val router = HopRouter({ delivered += it })
        router.addTransport(out)
        val frame = packet().encode()
        assertTrue(router.onRawPacketReceived(frame, "in-a"))
        assertFalse(router.onRawPacketReceived(frame, "in-b"))
        assertEquals(1, delivered.size)
        assertEquals(1, out.frames.size)
    }

    @Test fun forwardsAcrossTwoRelayNodesAndStopsAtTtlOne() {
        val bToC = TestTransport("b-c")
        val nodeB = HopRouter({})
        nodeB.addTransport(bToC)
        assertTrue(nodeB.onRawPacketReceived(packet().encode(), "a-b"))

        val cToD = TestTransport("c-d")
        val nodeC = HopRouter({})
        nodeC.addTransport(cToD)
        assertTrue(nodeC.onRawPacketReceived(bToC.frames.single(), "b-c"))
        val atD = PmPacket.decode(cToD.frames.single())
        assertEquals(2, atD.ttl)
        assertEquals(2, atD.hopCount)

        val terminalLink = TestTransport("terminal")
        val terminal = HopRouter({})
        terminal.addTransport(terminalLink)
        assertTrue(terminal.onRawPacketReceived(packet(id = 77, ttl = 1).encode(), "in"))
        assertTrue(terminalLink.frames.isEmpty())
    }

    @Test fun locallyOriginatedPacketIsNotRelayedBackWhenReflected() {
        val link = TestTransport("radio")
        val router = HopRouter({})
        router.addTransport(link)
        val frame = packet(id = 99).encode()
        assertTrue(router.sendOriginal(frame))
        assertEquals(1, link.frames.size)
        assertFalse(router.onRawPacketReceived(frame, "radio"))
    }

    @Test fun boundedDedupCacheEvictsOldestEntry() {
        val router = HopRouter({}, dedupCapacity = 2)
        assertTrue(router.onRawPacketReceived(packet(id = 1).encode(), "in"))
        assertTrue(router.onRawPacketReceived(packet(id = 2).encode(), "in"))
        assertTrue(router.onRawPacketReceived(packet(id = 3).encode(), "in"))
        assertTrue(router.onRawPacketReceived(packet(id = 1).encode(), "in"))
    }
}
