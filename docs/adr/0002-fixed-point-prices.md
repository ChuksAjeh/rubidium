# 0002. Fixed-point prices

- **Status:** Accepted
- **Date:** 08-12-2026

## Context

Prices and notionals (price x quantity) are compared
against risk limits and
sent to venues (in our project Rubidium core will be
simulating this by being both the broker and the exchange.)
so, the values need to be exact.

## Options considered

Initial choices are between:

- `double` - 64 bit binary floating point number. Initially
  a good choice; it's fast (maps directly to hardware FPU
  instructions), and great for computation. However, it has
  a flaw; it's numerically approximate. e.g. it cannot
  actually represent 0.1, it's an approximation.  
  so 0.1 + 0.2 != 0.3 at limit boundaries. NaNs can also
  leak through, and it can fail tick checks (price % tick).
  Additionally, doubles can suffer from echo-back. 100.1 but
  the value sent to the client is 100.099999 in FIX tags.
- `BigDecimal`- More exact but is immutable. Every
  operation will be with a copy which means allocation and
  we are turning off the GC (zero-allocation per thread on
  the hot path.) so this would cause issues such
  as GC pauses and latency spikes. The exactness also makes
  it slow (scale alignment, MathContext)

## Decision

Based on the above it seems like the best plan would be to
use `long` alongside a scale, so creating notionals. e.g.
100.02 x 10000, would be 1,000,200. the scale would come
from the tick size.

### Parsing client prices.

A price is rejected, never rounded, if price x 10,000 is not
a whole number (e.g. 100.00005) or if it is zero or
negative. The client owns the price; rounding it changes
their order. Off-tick prices are rejected for the same
reason.

### Overflow

We can capture overflows via Long.MaxValue or bounding. in
the case of an overflow, we will reject the order and send
a reject code. On the hot path this will need to be handled
as we cannot throw. So we will return an error code. we can
use
exact functions e.g. MultiplyExact. these will return error
codes.

For reporting and reconciliation we can still use
BigDecimal. This will be off the hot path where latency
does not matter as much.

## Consequences

+ Exact arithmetic, integer CPU speed, zero allocation, and
  `==` works.

- Every price must carry or imply its scale, and mixing
  scales is a bug that the compiler won't catch.
- The notional ceiling is about 9.2e18 / 10^scale (about
  9.2e14 at 10^4, about 9.2e10 at 10^8).
- Reference data becomes a dependency of price parsing.
- The parse-time bounds are a business limit as well as an
  overflow guard; raising them means redoing the overflow
  sum above.
- Reference data becomes a dependency of price parsing (tick
  size per symbol).
- Fixed income in yield or spread terms needs its own
  handling (`LastParPx`, tag 669) later.

Tests that hold this decision:

- "100.02" parses to 1,000,200 and formats back to 
  "100.02"; 1.0 and 1.00 parse to the same long.
- "100.00005", "0" and "-1" are rejected with a reject code.
- Quantity or price one past its bound is rejected; at the 
  bound it is accepted and the product does not overflow.

## Addendum (27-12-2026)

The Overflow section above says exact functions such as
`multiplyExact` return error codes. They do not, they throw
an `ArithmeticException`. So overflow is handled in two ways,
depending on who can cause it:

- Parsing a price - The client can cause this, so `parse`
  checks the bound before it multiplies and returns the
  `OVER_BOUND` reject code. It never throws for this.
- Price x quantity - Both values are bounded at 1e9 before
  they get here, so the most it can be is 10^18, which fits
  in a `long`. If it still overflows then we skipped a check
  and that is our bug. `Price.multiply` uses `multiplyExact`
  and lets it throw.

This is the same rule as ADR 0009: if the client can cause
it, return a reject code; if only our code can cause it,
throw.
