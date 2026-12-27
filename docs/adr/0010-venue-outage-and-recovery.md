# 0010. Venue outage and recovery

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Rubidium sits between the client and the venue. The link to
the venue can drop while the client is still connected and
still has orders resting there. While it is down we cannot
place or cancel anything, and we cannot see any fills that
happen. So we need to decide what the client is told, and how
we get back to the truth afterwards.

In v1.0 the venue is a test double on the core thread, so it
cannot drop. This applies once the venue has its own link
(from Step 10).

## Options considered

For the client session, the choices are between:

- Logout (35=5) - Initially a good choice; it stops new
  orders coming in. However, it has a flaw; it does not
  cancel the orders already resting at the venue. The client
  would be left blind, with live orders and no session to
  hear about them.
- Dropping the connection - Same problem, and the client gets
  no reason for it. It looks the same as a network fault.
- Staying connected and rejecting new orders - The client
  keeps the session and is told why.

For a cancel that arrives while the venue is down:

- Accept it - The cancel cannot reach the venue, so we would
  be telling the client the order is gone while it can still
  fill.
- Reject it - The client can try again once the venue is
  back.

For finding out what we missed:

- The journal - Only holds what we saw, so a fill that
  happened while the link was down is not in it.
- Resending the open orders - They may still be resting at
  the venue, so the client could be filled twice.
- Asking the venue - It knows what actually happened.

For the QuickFIX/J store, `MemoryStore` is lost on a restart
and `FileStore` is not.

## Decision

Based on the above it seems like the best plan would be to
stay connected, reject what we cannot do, and ask the venue
once it is back. The rule is that we never report a state the
venue has not confirmed.

### While the venue is down

A new order is rejected (35=8, 150=8, 39=8) with 58 set to
"venue unavailable". A cancel is rejected (35=9, 102=0) with
39 set to the last known state. This rejects the cancel, not
the order, so the order stays live.

### Recovery

The journal is our view and the venue is the truth. The
journal tells us which orders to ask about. If there is a gap
in the sequence numbers we send a ResendRequest (35=2), and
we reconcile the open orders with an order status request
(35=H) or a mass status request (35=AF).

### Late fills

A late fill is still a fill. We send 35=8 with 150=F, 39=1 or
39=2, and update CumQty, LeavesQty and AvgPx.

### Second cancel

Orders are never resent, only requests are. A second cancel
is a new 35=F with a new ClOrdID (11), and OrigClOrdID (41)
set to the order's current ClOrdID. MsgSeqNum (34) belongs to
the session; it is 11 and OrderID (37) that identify the
order.

### Client reconnects

This is the same thing with the roles swapped, now we are the
venue. The client sends us a ResendRequest and we replay from
our outbound store with 43=Y and the original sequence
numbers. The store is `FileStore`.

### Cancel on disconnect

This is on. If a link drops, the resting orders are cancelled
so that nobody is left with working orders they cannot see.

Still open: which link(s) it covers. It could be client to
gateway (we cancel the client's orders when they drop),
gateway to venue (the venue cancels everything when we drop),
or both.

## Consequences

+ The client always has a session, and a reason for each
  reject.
+ The order is still live in our state after a cancel reject,
  so a late fill is applied as normal and does not raise the
  alert for a venue event on a terminal order (ADR 0009).
+ We can still answer a ResendRequest after a restart.

- A client cannot cancel during an outage, and carries the
  risk of their resting orders until the venue is back.
- The last known state can be out of date.
- 35=H and 35=AF are needed on the venue side, and they are
  not in v1.0.
- With cancel on disconnect, a brief network blip can cancel
  every resting order on that link.
- `FileStore` writes to disk. With `FileStoreSync=N` (the
  default) it survives a process crash but not a power loss;
  `Y` closes that gap but costs a disk sync per write.

Tests that will support this decision:

- Venue down, new order -> 35=8, 39=8, 58 "venue
  unavailable"; the session stays logged on.
- Venue down, cancel an order with 30 of 100 filled -> 35=9,
  102=0, 39=1; the order stays live.
- Venue fills 20 more during the outage, then reconnects ->
  150=F, 39=1, CumQty 50, LeavesQty 50.
- Venue fills the rest during the outage -> 150=F, 39=2,
  LeavesQty 0.
- After recovery, no order has been sent to the venue twice.
- A second cancel with a new 11, and 41 set to the current
  ClOrdID, is accepted.
- Client reconnects with a gap -> the missed reports arrive
  with 43=Y and their original sequence numbers.
