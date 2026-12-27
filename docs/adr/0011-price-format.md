# 0011. Formatting prices

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Prices are held as a `long` at scale 10,000 (ADR 0002). To
send one in an execution report we need to turn it back into
text, e.g. 1,000,200 back to "100.02". This happens on the
hot path for every report, so it cannot allocate.

`parse` reads what the client sent. `format` only ever sees
our own state, so a bad value here is our bug, not theirs.

## Options considered

What should `format` return?

- `String` - Easy to use, but it is a new object on every
  call, which breaks zero allocation on the hot path.
- The number of bytes written - The encoder owns the buffer,
  `format` writes into it and says how far it got. No
  allocation.

What if the value is out of range?

- A reject code - This is what `parse` does. However, it has
  nowhere to go. `format` runs part-way through writing a
  report, often for a fill the venue has already confirmed,
  and we cannot reject a fact.
- `assert` - Costs nothing in production, because it is
  switched off there. So a bad price would go out.
- Throw - Stops before a half-written message is stored and
  replayed.

## Decision

Based on the above it seems like the best plan would be to
use `int format(long scaled, byte[] out, int off)`. It writes
ASCII bytes into `out` from `off` and returns how many it
wrote.

### Trailing zeros

These are trimmed, but we keep at least one digit after the
point. e.g. 1,000,000 is "100.0", 1,000,200 is "100.02" and 1
is "0.0001".

### Zero

Zero is allowed and is written as "0.0", because AvgPx is 0
before the first fill (ADR 0009). `format` is to format;
deciding whether a price can be zero is not its job (single
responsibility).

### Out of range

A value < 0 or > 1,000,000,000 throws
`IllegalStateException`. A null buffer also throws, as it
does in `parse`. It is the same rule as ADR 0009: if the
client can cause it, return a reject code; if only our code
can cause it, throw.

### Buffer space

The longest price in range is "99999.9999", which is 10
bytes. We allow 11 to be safe. The encoder checks this once
per message, before writing anything. If there is not enough
room then there is an issue with our encoding buffer and we
are in an illegal state, so the encoder throws
`IllegalStateException`.

## Consequences

+ Zero allocation, and one capacity check per message instead
  of one per field.
+ A bad price in our own state never reaches the client.

- The text may not match what the client typed. 100.0200 goes
  back as 100.02; the value is the same.
- `format` will not catch an order price that is wrongly 0.
  That has to be caught before it gets here.
- `format` trusts the encoder to have checked the space. If
  it has not, we get an `ArrayIndexOutOfBoundsException`
  part-way through a message.
- Raising the price bound means redoing the 11 bytes.

Tests that hold this decision:

- 1,000,000 -> "100.0"; 1,000,200 -> "100.02"; 1,012,500 ->
  "101.25"; 1 -> "0.0001"; 1,000,000,000 -> "100000.0"; 0 ->
  "0.0".
- 1,000,000,001 and a negative value throw.
- Writing at an offset leaves the bytes before it untouched.
- The return value is the number of bytes written, and the
  bytes after them are untouched.
