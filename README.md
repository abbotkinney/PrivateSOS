# PrivateSOS

Native Android foundation for a phone-to-phone mesh with multi-hop forwarding.

The first source milestone implements the fixed 16-byte PM hop preamble, strict packet framing, a bounded 512-ID deduplication cache, and a transport-neutral router that locally delivers once and relays with TTL/hop updates over active transports other than ingress.

**Important:** this is not yet a usable radio mesh. Bluetooth, Wi-Fi, peer discovery, capability negotiation, encryption, and authorization are not connected/implemented. The routing header is not authentication, authorization, or encryption. Do not use this prototype for sensitive messages.

The source repository is public; runtime message privacy is a separate property and requires cryptographic and access-control implementation.

See the app source and `core-tests/` for the current implementation and verification harness.