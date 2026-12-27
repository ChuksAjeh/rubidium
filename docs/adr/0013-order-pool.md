# 0013. The order pool

- **Status:** Accepted
- **Date:** 27-12-2026

## Context

Every new order needs somewhere to live while it is open. The
core thread cannot allocate on the hot path, so we cannot
make a new `Order` each time one arrives. The orders need to
be made once at start-up and then reused.

## Options considered

How do we get an `Order`?

- `new Order()` - Simple, and allocation in Java is fast.
  However, it has a flaw; every order becomes garbage once it
  is done, and that means GC pauses in a burst of orders.
- A pool - All the orders are made at start-up and we hand
  out slot numbers. No garbage, but a reused order can carry
  stale fields if it is not reset.

How do we find a free slot?

- A used/free array - Easy to follow, but finding a free slot
  is a scan. The fuller the pool gets the longer it takes, so
  it is a latency spike waiting to happen.
- A stack of free slot numbers - Taking a slot is one read
  and giving it back is one write, no matter how full the
  pool is.

## Decision

Based on the above it seems like the best plan would be to
use a fixed-size pool with a stack of free slot numbers.
`top` points at the top entry, so it is -1 when there is
nothing free. Only the core thread uses the pool, so there
are no locks.

### When the pool is empty

`acquire` returns -1. This is not an exception, because a
busy client can cause it.

### Releasing

`release` resets the order and puts its slot back. Releasing
the same slot twice would give two live orders the same
`Order` object. Only our own code can cause that, so it
throws. This costs one `boolean` per slot.

### ClOrdID

The ClOrdID is copied into a `byte[32]` that is made with the
order, as the message buffer it came from gets reused. There
is a second one for a cancel or replace that is waiting for
the venue, because the reply carries both (11 and 41).

### Still open

- When it is safe to release: when the order is terminal, or
  after its last report has been written. The venue's book or
  an index could still be holding the slot number.
- The capacity, and which reject the client gets when the
  pool is empty.
- Where the ClOrdID of a finished order is kept, so we can
  still spot a duplicate later in the day.

## Consequences

+ Zero allocation per order, and `acquire` and `release` cost
  the same whether the pool is empty or nearly full.
+ The slot freed last is handed out next, so it is likely
  still in the CPU cache.

- Orders are mutable and shared, so anything holding an old
  slot number will read someone else's order.
- A new field on `Order` has to be added to `reset` as well,
  and the compiler won't catch it if we forget.
- The pool can run out, so the capacity has to be chosen.

Tests that hold this decision:

- Acquire until the pool is empty -> the next one gets -1.
  Release a slot, and acquire gives that slot back.
- A released order is the same object, and reads empty.
- Releasing a slot twice throws.
- `reset` clears every field and keeps the same arrays.
