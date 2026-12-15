# 0009. The order state machine and reject codes

- **Status:** Accepted
- **Date:** 15-12-2026

## Context

Every order event (accept, fill, cancel request, cancel
confirm, replace request, reject, expire) changes an
order's state and quantities and produces a FIX report.
The state machine runs on the core thread, so it must be
exact, allocate nothing, and survive adding
pending states without breaking acceptance tests.

## Options considered

- **States:** add the pending states (39=A, 6, E) now, or
  only when the venue gets its own thread.
- **Errors:** throw an exception for an illegal event or a
  bad input, or return a reject code.
- **Replace below CumQty:** amend OrderQty to CumQty and
  report Filled (what the oracle scenario does), or reject
  the replace (what many firms do).
- **AvgPx:** store a running AvgPx and update it on each
  fill, or store exact traded value and divide when encoding.

## Decision

**States from day one:** New, PartiallyFilled, Filled,
Cancelled, Rejected and Expired. 

**Terminal states:** Filled, Cancelled, Rejected, Expired.
- A *client* request on a terminal order (for example a
  cancel that arrives after the last fill) is routine: reply
  35=9 with 102=0 (too late), 434 set to the request type,
  and 39 set to the order's current status. No alert.
- A *venue* event on a terminal order (for example a fill on
  an order we think is Cancelled) means our state and the
  venue's have diverged: reject it and raise an alert.
- Fills can still arrive between a cancel request and its
  confirm; they are applied, which is why cancel request and
  cancel confirm are separate events.

**Quantities.** Invariant on every report: CumQty +
LeavesQty <= OrderQty, with equality while the order is live
and LeavesQty = 0 once it is terminal. CumQty never
decreases. A cancelled or expired order keeps its CumQty; a
rejected order has CumQty 0, LeavesQty 0 and AvgPx 0.

**Replace.** For a new OrderQty:
- below CumQty: **reject** (35=9, 434=2). The order is
  untouched and stays live; the client must cancel if they
  want out. We do not rewrite a client's instruction into
  one they did not send (the same principle as rejecting
  rather than rounding a price, ADR 0002).
- equal to CumQty: accept, LeavesQty 0, 150=5 and 39=2.
- above CumQty: normal replace, LeavesQty = new OrderQty -
  CumQty.

This **deviates from the oracle**, which amends to CumQty
and reports Filled. The oracle test for that scenario is
rewritten to assert Rubidium's behaviour, named after the
scenario number, and points here. It is not disabled or
deleted.

**AvgPx.** The `Order` stores exact traded value,
sum(LastPx x LastQty), updated on every fill. AvgPx =
traded value / CumQty, computed only when encoding a report
and rounded half-even at scale 10,000 (ADR 0002). It is 0
before the first fill. Traded value cannot overflow because
CumQty <= OrderQty and LastPx is bounded (ADR 0002).

**Errors.** `Price.parse` and every state-machine method
return a reject-code enum; each code maps to the FIX field
and value we send (103 on 35=8, 102 on 35=9). Nothing on the
core thread throws for a business outcome: a thrown
exception walks the stack and allocates, and the client
controls how often it fires, so a hostile or busy client
could force GC pauses on everyone. Exceptions are kept for
bugs and "cannot safely continue": bad config at start-up, a
broken invariant (for example CumQty > OrderQty), journal
corruption on replay, and the `multiplyExact` backstop. A
broken invariant on the core thread is logged and the core
halts (fail-stop) rather than trading on state known to be
wrong.

## Consequences

+ Illegal and late events are cheap, allocation-free and
  map straight onto FIX replies.
+ Step 5 acceptance tests assert on outcomes, not message
  sequences, so they pass unchanged in Step 10: the final
  report's 39, CumQty and LeavesQty; LastQty on 150=F reports
  summing to CumQty; the invariant on every report; and New
  before Filled once pending reports (39=A/6/E) are filtered
  out.
-  Rows for the pending states and changes what
  clients see will be done later.
- A client who sends a replace below CumQty still has
  quantity working; this is documented behaviour, not a bug.

Tests that hold this decision:
- Every cell of the grid is asserted.
- Fill 100, then cancel request -> 35=9, 102=0, order stays Filled.
- Fill 60, cancel request, fill 20, cancel confirm -> Canceled, CumQty 80, LeavesQty 0.
- Cancel confirmed, then a venue fill -> rejected, alert, CumQty unchanged.
- Fill 30 then expire -> 39=C, CumQty 30, LeavesQty 0. Reject on entry -> 39=8, all zero.
- 100 qty, fill 60: replace to 50 -> 35=9, 434=2, LeavesQty 40; to 60 -> 150=5, 39=2; to 80 -> LeavesQty 20.
- 1 @ 100.0001 + 1 @ 100.0002 -> AvgPx 100.0002 (half-even); no fills -> AvgPx 0.
- A property test (jqwik, or a seeded `SplittableRandom`) checks the invariant after every random event and prints its seed on failure.
- Forcing CumQty > OrderQty throws.
