## Devlog - 2026-12-13/2026-12-15 - Pricing and the Order State Machine

### Learnings Heading:

This is linked to ADR [0002-fixed-point-prices](../adr/0002-fixed-point-prices.md)
and ADR [0009-order-state-machine](../adr/0009-order-state-machine.md)

#### Prices

I was trying to understand how prices typically would be
stored before being sent to the gateway from the client.
It turns out there is some thinking behind it that is
required. For example, Double vs BigDecimal? It turns out the answer is neither,
(sort of).

`Double` was my initial choice, as you represent a wide range
of prices £100 (100.0), £100.10 (100.10), 80pence (0.80).
Digging further I found that doubles are great because they
map directly to hardware FPU instructions making them
really fast and great for computation. But they also have a
flaw; they are approximations. 0.8 (my earlier example) is
not really 0.8. This may be acceptable just representing
the price but as we do computation with multiple positions
for totals; expanding an order, part selling an order, etc.
That gap in error grows. 0.1 + 0.2 != 0.3. There is the
additional issue of echo back: the client sets the price to
be 100.1 and sends this to the gateway, what is sent back
is 100.099999 in FIX tags. Lastly you also have to worry
about `NaN` values.

The alternative when researching, was `BigDecimal`. This is
more exact, 0.1 does mean 0.1. But BigDecimal objects are
immutable, so every operation creates a new object. This is
problematic because we are trying to do things on the hot
path, i.e zero allocation per thread (note: we are not
turning the GC off, we just don't want to give it any work
on the core thread). this could cause issues such as GC
pauses and latency spikes. Additionally, what you gain in
accuracy you lose in speed, computation with BigDecimal is
slower in comparison to a Double. One gotcha I didn't know
about: `equals` compares the scale too, so 1.0 does not
equal 1.00. You have to use `compareTo`.

The solution I found was to use fixed-point prices, i.e
price x scale. 100.02 x 10000 becomes 1,000,200. Which can
be represented via a `long`. (I originally called these
notionals, but a notional is price x quantity, which is a
different thing.) This is a lot easier to handle and is a
nice in-between, no allocation and fast as well due to
mapping directly to CPU ALU instructions whilst not
approximating. The scale is 10,000 (4 decimal places).

That is not to say we do not use double or BigDecimal at
all. They can be used for reporting or reconciliation where
latency does not matter.

#### Overflow and rounding

Using a `long` brings its own problems. The first is
overflow. `Long.MAX_VALUE` is about 9.22 x 10^18, so at a
scale of 10,000 the biggest price x qty is about $922
trillion. No honest order gets near that, but the input
comes from a FIX message, which can be fat-fingered or
hostile. My first thought was to check if the result turns
negative. Turns out that doesn't work, the overflow wraps
and can land positive (4 trillion shares at 500 comes out
as a positive number). Worse, a wrapped value means a check
like `px * qty > limit` just passes and the order is
accepted. Java doesn't tell you, it's silent.

The fix is to bound price and quantity when parsing (e.g.
qty <= 10^9, price <= 100,000) so the product can never
overflow in the first place. `Math.multiplyExact` stays as
a backstop that should never fire.

The second is rounding. If a client sends a price with more
decimals than the scale (e.g. 100.00005), price x scale is
not a whole number so it can't be stored. We reject it
rather than round it. The client owns the price, rounding
it would be changing their order for them. Prices we
compute ourselves (AvgPx) are different, we can't reject
our own maths, so those round half-even.

#### The Order State Machine

An order has six states from day one: New, PartiallyFilled,
Filled, Cancelled, Rejected and Expired. The pending states
(PendingNew, PendingCancel, PendingReplace) come in Step 10
when the venue gets its own thread. I initially thought
PartiallyFilled was a terminal state, it isn't. The order
is still live and can still be filled, cancelled or
replaced. The terminal ones are Filled, Cancelled, Rejected
and Expired.

Some things I didn't expect:
- A cancel that arrives after the order has already filled
  is normal, it happens all the time. The client just gets
  an Order Cancel Reject (35=9) saying too late to cancel.
  No alert. But if the venue sends a fill for an order we
  think is cancelled, that IS an alert, because our state
  and the venue's no longer match.
- CumQty + LeavesQty = OrderQty only holds while the order
  is live. Cancel a 100 share order after 60 fills and you
  get CumQty 60, LeavesQty 0 (not 40, nothing is left to
  execute).
- A replace that lowers the quantity below what's already
  filled is rejected. The FIX scenario I'm using as my test
  oracle does it differently (it amends the order to the
  filled quantity and marks it Filled), so that's a
  deviation, and it's written down in ADR 0009. A replace
  to exactly the filled quantity is fine, it just becomes
  Filled.
- AvgPx is a division, so I keep the exact traded value
  (sum of price x quantity for each fill) on the order and
  only divide when sending a report. That way the rounding
  only happens once and doesn't build up. Before the first
  fill it's 0.

#### Reject codes, not exceptions

My instinct was to throw an exception for bad prices and
illegal events. On the hot path that's a bad idea. Creating
an exception walks the stack and allocates, and the client
controls how often it happens, so a bad (or busy) client
could cause GC pauses for everyone. Instead, the methods
return a reject code, which maps straight onto the FIX
reject reason we send back. Exceptions are kept for actual
bugs, like CumQty going above OrderQty, and if that happens
the core stops rather than carry on with bad state.

### Next Steps:
- Finish implementing the Price class.
- Impl the OrderState class and the transition table.
- Unit tests for every cell of the table, then the property
  test (check jqwik runs under JUnit 6 first).
