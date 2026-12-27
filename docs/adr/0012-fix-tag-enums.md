# 0012. One enum per FIX tag

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Some FIX tags hold a single character that stands for
something, e.g. 54=1 is Buy. The gateway reads some of these
from the client on the hot path and sends others back. So we
need to go from the character to something the core can use,
and back again, without allocating.

## Options considered

Why not `valueOf` or a `Map<Character, OrderStatus>`?

- `valueOf` - Looks up the name of the constant ("BUY") and
  not the character ('1'). We could loop over `values()`
  instead, but that copies its array on every call.
- `Map<Character, OrderStatus>` - Does look up by character,
  but it boxes the key and hashes it.
- An array indexed by the character - One read. The array is
  allocated once, when the class loads, so a lookup is low
  cost.

## Decision

Based on the above it seems like the best plan would be to
use one enum per tag, where each constant holds its wire
character:

- Read from the client: `Side` (54), `OrderType` (40) and
  `TimeInForce` (59). These have a 128-slot array, with
  `UNKNOWN` in every slot we do not use.
- Only sent: `OrderStatus` (39) and `ExecType` (150). These
  do not need an array because we do not decode them.

One enum per tag stops us mixing up tags whose values look
alike. e.g. F is a cancel request in tag 35 and a trade in
tag 150.

Reject reasons (103 and 102) are numbers and not characters,
so they stay in the one reject-code enum (ADR 0009).

### Why byte?

FIX arrives as ASCII bytes. The decoder reads a byte straight
out of the buffer, and storing the wire value as a `byte`
means we compare byte to byte with no conversion, at 1 byte
per value. It's also exactly what the encoder writes back.

### Why the cast?

`'F'` is a `char` literal, which is 16 bits. Java lets a
constant `char` go into a `byte` field without a cast, but
not into a method or constructor argument, so `FILLED('2')`
won't compile against a `byte` parameter. Hence `(byte) '2'`.
It's the same reason in every enum.

## Consequences

+ Constant-time lookup, zero allocation, and the compiler
  catches an `ExecType` used as an `OrderStatus`.
+ A character we do not support gives `UNKNOWN`, which we can
  reject. A `null` would mean a bug in our table.

- `UNKNOWN` does not tell us what the client sent. The reject
  text (58) has to take that from the message.
- Only one character is read, so the gateway has to check the
  length of the field first (54=12 is not Buy).
- Supporting a new value, e.g. sell short (54=5), means
  adding a constant.
