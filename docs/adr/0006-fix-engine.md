# 0006. FIX engine: QuickFIX/J first, then Artio, and the media driver

- **Status:** Proposed
- **Date:** 2026-11-28

## Context

<!-- To write. -->

<!-- Plan Steps 5 and 7: the smallest interface both engines can implement, so the core never sees FIX; the media driver choice and its latency and operational cost. -->

## Options considered

- QuickFIX/J as the acceptor, behind our own `Gateway` interface (Step 5)
- Artio as the acceptor behind the same interface (Step 7), with the QuickFIX/J adapter kept as a fallback
- Aeron media driver embedded in the gateway's JVM
- Aeron media driver as its own process

## Decision

<!-- To write. -->

## Consequences

<!-- To write. -->
