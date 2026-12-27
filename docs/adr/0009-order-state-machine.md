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

**States from day one:** PendingNew, New, PartiallyFilled,
Filled, Cancelled, Rejected and Expired.

PendingNew (39=A) is where every order starts, until the
venue accepts or rejects it. We need it because New means the
venue has accepted the order, and we never report a state
that has not been confirmed (ADR 0010). It is only used
internally for now; clients still see New first. Reporting it
comes with the other pending states in Step 10.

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

**Transition grid.** This is the table in `Transitions`.

| | accept | reject | fill | cancel request | cancel confirm | replace request | expire |
|---|---|---|---|---|---|---|---|
| **PendingNew** | New | Rejected | VENUE | EARLY | VENUE | EARLY | VENUE |
| **New** | VENUE | VENUE | PartiallyFilled or Filled | no change | Cancelled | New or REJECT | Expired |
| **PartiallyFilled** | VENUE | VENUE | PartiallyFilled or Filled | no change | Cancelled | PartiallyFilled, Filled or REJECT | Expired |
| **Filled** | VENUE | VENUE | VENUE | LATE | VENUE | LATE | VENUE |
| **Cancelled** | VENUE | VENUE | VENUE | LATE | VENUE | LATE | VENUE |
| **Rejected** | VENUE | VENUE | VENUE | LATE | VENUE | LATE | VENUE |
| **Expired** | VENUE | VENUE | VENUE | LATE | VENUE | LATE | VENUE |

- LATE is `TOO_LATE_TO_CANCEL` (35=9, 102=0).
- EARLY is `ORDER_NOT_ACCEPTED_YET` (35=9, 102=99).
- VENUE is `VENUE_OUT_OF_STEP`. This raises the alert and is
  never sent to the client.
- REJECT is a legal event with a bad quantity: below CumQty,
  or outside 1 to 1,000,000,000. The order is untouched.

**What the table decides.** A fill can be partial or final,
so a cell cannot always know the next status. The table only
says if the event is legal or which reject code it gets, and
the method for that event works out the status from the
quantities. The result is a `long`: 0 is legal and a negative
value is a reject code, the same as `Price.parse`.

**States and events.** The states are the `OrderStatus` enum
(39), not a separate internal one. A replace request does the
whole change; there is no replace confirm yet.

**A second request while one is in flight.** This cannot
happen in v1.0, as long as the core polls the venue after
every input. Each request is answered before the next one is
read. It is left to Step 10, when PendingCancel and
PendingReplace arrive.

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
