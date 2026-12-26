# PrivateSOS

Native Android phone-mesh application. The current source contains a transport-independent PM packet codec and multi-hop router, a minimal Android shell, and JVM tests.

## PM hop preamble

The wire header is exactly 16 bytes: offsets 0–1 magic bytes 0x50, 0x4D; offset 2 TTL; offset 3 hop count; offset 4 packet type (0x01 text, 0x02 Opus voice, 0xFF SOS); offsets 5–12 random 64-bit packet ID; offsets 13–14 unsigned big-endian payload length; offset 15 flags/transport mask. Payload bytes follow unchanged.

The router validates frame length and packet type, deduplicates packet IDs in a bounded 512-entry cache, delivers each accepted packet locally once, and forwards to active transports other than ingress after decrementing TTL and incrementing hop count. It also suppresses reflected locally-originated packets.

The preamble is routing metadata. It does not provide sender authentication, peer authorization, or encryption. Repository visibility is independent of runtime communication privacy.

## Build and test

With JDK 17, Gradle 8.9, and Android SDK platform 35 installed:

    gradle assembleDebug testDebugUnitTest

The Android shell currently reports that radio transports are not connected. Bluetooth discovery/GATT, Wi-Fi transports, capability negotiation, key management, and physical multi-phone relay testing remain unimplemented. No installable APK or real-world mesh operation is claimed until those are built and tested.
