# Acceptance

Planned. End-to-end tests that start a real gateway and drive it over FIX: QuickFIX/J client scenarios for well-formed traffic, and a raw FIX test client for negative tests (bad checksum, unknown message type, missing tag, duplicate client order ID, sequence number too low, heartbeat timeout). They run in the integration-test phase through Maven Failsafe.
