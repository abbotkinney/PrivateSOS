package org.privatesos.core

/** Fixed 16-byte PrivateSOS hop preamble. Payload bytes are opaque to the router. */
data class PmPacket(
    val ttl: Int,
    val hopCount: Int,
    val type: Int,
    val packetId: Long,
    val flags: Int,
    val payload: ByteArray
) {
    fun encode(): ByteArray {
        require(ttl in 0..255 && hopCount in 0..255 && type in 0..255 && flags in 0..255)
        require(payload.size <= 0xffff)
        val out = ByteArray(HEADER_SIZE + payload.size)
        out[0] = MAGIC_0.toByte(); out[1] = MAGIC_1.toByte()
        out[2] = ttl.toByte(); out[3] = hopCount.toByte(); out[4] = type.toByte()
        for (i in 0..7) out[5 + i] = (packetId ushr (56 - i * 8)).toByte()
        out[13] = (payload.size ushr 8).toByte(); out[14] = payload.size.toByte()
        out[15] = flags.toByte()
        payload.copyInto(out, HEADER_SIZE)
        return out
    }

    fun forwarded(): PmPacket {
        require(ttl > 1) { "TTL exhausted" }
        require(hopCount < 255) { "hop count overflow" }
        return copy(ttl = ttl - 1, hopCount = hopCount + 1)
    }

    companion object {
        const val HEADER_SIZE = 16
        const val MAGIC_0 = 0x50
        const val MAGIC_1 = 0x4d
        const val TEXT = 0x01
        const val OPUS_VOICE = 0x02
        const val SOS = 0xff

        fun decode(raw: ByteArray): PmPacket {
            require(raw.size >= HEADER_SIZE) { "packet shorter than 16-byte preamble" }
            require((raw[0].toInt() and 0xff) == MAGIC_0 && (raw[1].toInt() and 0xff) == MAGIC_1) { "bad PM magic" }
            val ttl = raw[2].toInt() and 0xff
            val hops = raw[3].toInt() and 0xff
            val type = raw[4].toInt() and 0xff
            require(type == TEXT || type == OPUS_VOICE || type == SOS) { "unsupported packet type" }
            require(ttl > 0) { "TTL must be nonzero" }
            var id = 0L
            for (i in 0..7) id = (id shl 8) or (raw[5 + i].toLong() and 0xffL)
            val payloadLength = ((raw[13].toInt() and 0xff) shl 8) or (raw[14].toInt() and 0xff)
            require(raw.size == HEADER_SIZE + payloadLength) { "payload length mismatch" }
            val flags = raw[15].toInt() and 0xff
            return PmPacket(ttl, hops, type, id, flags, raw.copyOfRange(HEADER_SIZE, raw.size))
        }
    }
}
