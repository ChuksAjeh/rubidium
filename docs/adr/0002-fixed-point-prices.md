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
- `BigDecimal`- More exact but is immutable. Every 
  operation will be with a copy which means allocation and 
  we are turning off the GC so this would cause issues such 
  as GC pauses and latency spikes.
## Decision
Based on the above it seems like the best plan would be to 
use `long` alongside a scale, so creating notionals. e.g. 
100.02 x 10000, would be 1,000,200. the scale would come 
from the tick size. 
We can capture overflows via Long.MaxValue or bounding. in 
the case of an overflow, we will reject the order and send 
a reject code. On the hot path this will need to be handled 
as we cannot throw. So we will send an  alert.
Prices are normalised. Anything off tick or more decimals 
(e.g. 100.2 vs 100.025) will be rejected. Prices we compute 
(average price, fees, P&L) round half-even.

For reporting and reconciliation we can still use 
BigDecimal. This will be off the hot path where latency 
does not matter as much.
## Consequences
+ Exact arithmetic, integer CPU speed, zero allocation, and `==` works.
- Every price must carry or imply its scale, and mixing scales is a bug that the compiler won't catch.
- The notional ceiling is about 9.2e18 / 10^scale (about 9.2e14 at 10^4, about 9.2e10 at 10^8).
- Reference data becomes a dependency of price parsing.
- Fixed income in yield or spread terms needs its own handling (`LastParPx`, tag 669) later.
