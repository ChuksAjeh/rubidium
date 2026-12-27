# 0011. Formatting prices

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Prices are held as a `long` at scale 10,000 (ADR 0002). To
send one in an execution report we have to turn it back into
text, e.g. 1,000,200 into "100.02". This happens on the hot
path for every report, so it cannot allocate.

`Price.parse` reads what a client sent. `Price.format` is
different: it only ever sees our own state, so a bad value
here is our bug, not theirs.

## Options considered

- **Trailing zeros:** always write 4 decimals (100.0200),
  trim them all (100), or trim but keep at least one
  (100.0).
- **Output:** return a `String`, which allocates on every
  call, or write bytes into a buffer the caller owns.
- **Buffer too small:** check inside `format` on every call
  and return a reject code, or have the encoder check once
  for the whole message.
- **Value out of range:** return a reject code as `parse`
  does, use `assert`, or throw.
- **Zero:** throw on it, and have the encoder write a zero
  AvgPx itself, or let `format` print it.

## Decision

`int format(long scaled, byte[] out, int off)` writes ASCII
bytes into `out` from `off` and returns how many it wrote.

**Trailing zeros** in the fraction are trimmed, but at least
one fraction digit is kept:

| Scaled | Text |
|---|---|
| 1,000,000 | 100.0 |
| 1,000,200 | 100.02 |
| 1 | 0.0001 |
| 0 | 0.0 |

**Capacity.** The longest price in range is 99999.9999, which
is 10 bytes. We allow 11 for each price, to be safe. The
encoder checks once per message, before it writes anything,
and throws `IllegalStateException` if the buffer is too
small, because that means something is wrong with our own
encoding buffer. `format` does not check again.

**Zero** is allowed. AvgPx is 0 before the first fill and on
a rejected order (ADR 0009), and it has to be written like
any other price. `format` only formats; deciding whether a
price is allowed to be zero is the job of `parse` and the
state machine (single responsibility).

**Out of range.** A value < 0 or > 1,000,000,000 throws
`IllegalStateException`. We do not return a reject code,
because it has nowhere to go: `format` runs part-way through
writing an execution report, often for something the venue
has already confirmed, and we cannot reject a fill that
happened (ADR 0010 covers what the client is told when the
venue is down). Carrying on would leave a half-written message to
be stored and replayed. We do not use `assert`, because
asserts are off in production.

**A null buffer** throws, as it does in `parse`.

This is the same rule as ADR 0009: if a client can cause it,
return a reject code; if only our own code can cause it,
throw.

## Consequences

+ No allocation, and one capacity check per message instead
  of one per field.
+ A bad price in our own state stops us, rather than going
  out to a client.

- The text may not match what the client typed: 100.0200
  goes back as 100.02. The value is the same.
- `format` will not catch an order price or LastPx that is
  wrongly 0. That has to be caught before it gets here.
- `format` trusts its caller. An encoder that skips the
  capacity check gets an `ArrayIndexOutOfBoundsException`
  part-way through a message.
- Raising the price bound means redoing the 11 bytes.

Tests that hold this decision (`PriceTest`):

- 1,000,000 -> "100.0"; 1,000,200 -> "100.02"; 1,012,500 ->
  "101.25"; 1 -> "0.0001"; 1,000,000,000 -> "100000.0".
- 0 -> "0.0".
- 1,000,000,001 and a negative value throw.
- Writing at an offset leaves the bytes before it untouched.
- The return value is the number of bytes written, and the
  bytes after them are untouched.
