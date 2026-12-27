# 0010. Venue outage and recovery

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Rubidium sits between two parties: the client and the venue.
The link to the venue can drop while the client is still
connected, still has orders resting at the venue, and is
still sending us requests. While it is down we cannot place
or cancel anything, and we cannot see fills that happen.

So we need to decide what the client is told during the
outage, and how we get back to the truth afterwards.

In v1.0 the venue is a test double on the core thread, so it
cannot drop. This decision applies once the venue has its
own link and answers later (from Step 10).

## Options considered

**New orders while the venue is down:**
- Log the client out (35=5). Logout does not cancel the
  orders already resting at the venue, and it takes away the
  channel the client needs to hear about them.
- Drop the connection. Same problem, and the client gets no
  reason.
- Stay connected and reject each new order with a reason.

**A cancel while the venue is down:**
- Accept it and report the order as Cancelled. We would be
  telling the client something the venue has not confirmed,
  and the order could still fill.
- Reject the cancel and report the last state we know.

**Getting back in step after reconnecting:**
- Trust our own journal. It has no record of what happened at
  the venue while the link was down.
- Resend the open orders. They may still be resting at the
  venue, so this risks a double execution.
- Ask the venue, and correct our state to match.

**Client message store (QuickFIX/J):** `MemoryStore`, which
is lost on a restart, or `FileStore`, which survives one.

## Decision

The main rule: **never report a state the venue has not
confirmed.**

**During the outage.** We stay connected to the client.
- A new order is rejected: 35=8, 150=8, 39=8, with 58 set to
  "venue unavailable".
- A cancel is rejected: 35=9, 102=0, with 39 set to the
  order's last known state. The order stays live in our
  state machine.

**Recovery.** The journal is our view; the venue is the
truth. The journal tells us which orders to ask about, and
the venue tells us what happened to them. When the venue
link comes back:
1. Compare sequence numbers to detect a gap, and send a
   ResendRequest (35=2) for what we missed.
2. Reconcile open orders with an order status request (35=H)
   or a mass status request (35=AF).

**Late fills.** A fill that happened during the outage is
reported to the client when we learn of it: 35=8 with 150=F,
39=1 or 39=2, and CumQty, LeavesQty and AvgPx updated.

**Orders are never resent, only requests are.** If the
client still wants out, they send a second cancel: a new
35=F with a new ClOrdID (11), and OrigClOrdID (41) set to
the order's current ClOrdID.

**Identity.** MsgSeqNum (34) belongs to the session. ClOrdID
(11) and OrderID (37) identify the order. We match orders on
11 and 37, never on 34.

**When the client reconnects.** Their ResendRequest is
served from our outbound store, with PossDupFlag set (43=Y)
and the original sequence numbers. The store is QuickFIX/J's
`FileStore`.

## Consequences

+ The client always has a live session and a reason for each
  reject.
+ A cancel reject never hides a fill: the order is still live
  in our state, so a late fill is applied as normal and does
  not trip the "venue event on a terminal order" alert (ADR
  0009).
+ After a restart we can still answer a client's
  ResendRequest.

- A client cannot cancel during an outage, and carries the
  risk of the resting orders until the venue is back.
- The last known state can be out of date. It is what we
  know, not what is true at the venue.
- Reconciliation needs 35=H and 35=AF on the venue side,
  which are not in v1.0.
- `FileStore` writes to disk. With `FileStoreSync=N` (the
  default) it survives a process crash but not a power loss;
  `Y` closes that gap and costs a disk sync per write.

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
