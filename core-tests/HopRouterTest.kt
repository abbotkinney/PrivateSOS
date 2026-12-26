import org.privatesos.core.*

private class FakeTransport(override val id: String) : HopTransport {
    override var isActive: Boolean = true
    val sent = mutableListOf<ByteArray>()
    override fun send(packet: ByteArray) { sent += packet }
}
private fun checkThat(value: Boolean, message: String) { if (!value) error(message) }

fun main() {
    val original = PmPacket(4, 0, PmPacket.TEXT, 0x0102030405060708L, 0x80, "hello".toByteArray())
    val encoded = original.encode()
    checkThat(encoded.size == 21, "header + payload size")
    checkThat(encoded[0] == 0x50.toByte() && encoded[1] == 0x4d.toByte(), "PM magic")
    checkThat(PmPacket.decode(encoded).payload.decodeToString() == "hello", "round trip")

    val a = FakeTransport("A"); val b = FakeTransport("B"); val c = FakeTransport("C")
    val delivered = mutableListOf<PmPacket>()
    val router = HopRouter({ delivered += it })
    router.addTransport(a); router.addTransport(b); router.addTransport(c)
    checkThat(router.onRawPacketReceived(encoded, "A"), "first receive accepted")
    checkThat(delivered.size == 1, "delivered once")
    checkThat(a.sent.isEmpty() && b.sent.size == 1 && c.sent.size == 1, "exclude ingress and relay to other transports")
    val hop1 = PmPacket.decode(b.sent.single())
    checkThat(hop1.ttl == 3 && hop1.hopCount == 1, "TTL decrement and hop increment")
    checkThat(!router.onRawPacketReceived(b.sent.single(), "B"), "same packet suppressed on another transport")
    checkThat(delivered.size == 1, "duplicate not delivered")

    val relayRouter = HopRouter({ delivered += it })
    val d = FakeTransport("D"); val e = FakeTransport("E")
    relayRouter.addTransport(d); relayRouter.addTransport(e)
    checkThat(relayRouter.onRawPacketReceived(b.sent.single(), "D"), "second hop accepted by next node")
    val hop2 = PmPacket.decode(e.sent.single())
    checkThat(hop2.ttl == 2 && hop2.hopCount == 2, "second hop progression")

    checkThat(!router.onRawPacketReceived(encoded.copyOfRange(0, 10), "A"), "short frame rejected")
    val corruptLength = encoded.copyOf().also { it[14] = 99 }
    checkThat(!router.onRawPacketReceived(corruptLength, "A"), "length mismatch rejected")
    val expired = original.copy(ttl = 1, packetId = 99L).encode()
    val terminal = HopRouter({})
    val x = FakeTransport("X"); val y = FakeTransport("Y")
    terminal.addTransport(x); terminal.addTransport(y)
    checkThat(terminal.onRawPacketReceived(expired, "X"), "TTL 1 delivered")
    checkThat(y.sent.isEmpty(), "TTL 1 not relayed")
    println("PASS: PM codec, framing validation, dedup, ingress exclusion, two-hop forwarding, TTL stop")
}
