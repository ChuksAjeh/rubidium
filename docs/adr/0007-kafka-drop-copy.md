# 0007. Kafka drop copy: key, serialisation and delivery guarantee

- **Status:** Proposed
- **Date:** 2026-11-29

## Context

<!-- To write. -->

<!-- Plan Step 9: what the key gives up, who else might read the topic, how the publisher buffers when Kafka is down without blocking the core thread, and the commit-then-crash cases. -->

## Options considered

- Key: account (per-account ordering), or another key
- Serialisation: our binary layout, JSON or Avro
- Delivery: at-least-once with an idempotent consumer keyed on execution ID, or stronger

## Decision

<!-- To write. -->

## Consequences

<!-- To write. -->
