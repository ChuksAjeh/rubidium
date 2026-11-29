# 0008. The venue's price-level structure

- **Status:** Proposed
- **Date:** 2026-11-29

## Context

<!-- To write. -->

<!-- Plan Step 3: how levels are held, how an order is removed from the middle of a level in constant time, and which changes keep queue priority. -->

## Options considered

- `TreeMap` of price levels (simple, allocates on insert: a known allocation to remove in Step 6)
- A pre-allocated array or primitive-keyed map of levels
- Intrusive linked list of orders per level, with an order ID index such as Agrona's `Long2ObjectHashMap`

## Decision

<!-- To write. -->

## Consequences

<!-- To write. -->
