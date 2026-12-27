# 0012. One enum per FIX tag

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Several FIX tags hold a single character that stands for
something, e.g. 54=1 is Buy. The gateway reads some of these
from the client on the hot path and sends others back. We
need to turn the character into something the core can use,
and back again, without allocating.

## Options considered

- **Raw characters:** no work, but nothing stops one tag's
  value being used for another. F is a cancel request in tag
  35 and a trade in tag 150.
- **`valueOf` or a loop over `values()`:** `valueOf` looks up
  the constant's name ("BUY"), not its character ('1').
  `values()` copies its array on every call, so a loop over it
  allocates.
- **`Map<Character, Side>`:** boxes the key and hashes it on
  every lookup.
- **An array indexed by the character:** one read. It is
  filled once, when the class loads.

## Decision

One enum per tag, and each constant holds its wire
character.

| Tag | Enum | Direction | Constants |
|---|---|---|---|
| 54 | `Side` | read | BUY 1, SELL 2 |
| 40 | `OrderType` | read | MARKET 1, LIMIT 2 |
| 59 | `TimeInForce` | read | DAY 0, IOC 3 |
| 39 | `OrderStatus` | sent | NEW 0, PARTIALLY_FILLED 1, FILLED 2, CANCELED 4, REJECTED 8, EXPIRED C |
| 150 | `ExecType` | sent | NEW 0, CANCELED 4, REPLACED 5, REJECTED 8, EXPIRED C, TRADE F |

The tags we read have a 128-slot array, one slot per ASCII
character, with `UNKNOWN` in every slot we do not use. It is
never `null`; a `null` would be a bug in our table. The tags
we only send have no array, because we never decode them.

Reject reasons (103 and 102) are not part of this. They are
numbers, not characters, and stay in the one reject-code enum
from ADR 0009.

## Consequences

+ The compiler stops us passing an `ExecType` where an
  `OrderStatus` is expected.
+ A lookup costs one array read and allocates nothing. Enum
  constants are made once per JVM.
+ A client sending a character we do not support gets
  `UNKNOWN`, which we can turn into a reject.

- `UNKNOWN` does not say what the client sent. The reject
  text (58) has to take that from the message.
- `fromWire` reads one character, so the gateway must check
  the field is one character long first (54=12 is not Buy).
- Supporting a new value, e.g. sell short (54=5), means a new
  constant.
