## Devlog - 27-12-2026 - Price format and tag enums

This is linked to ADR [0009-order-state-machine](../adr/0009-order-state-machine.md),
ADR [0010-venue-outage-and-recovery](../adr/0010-venue-outage-and-recovery.md),
ADR [0011-price-format](../adr/0011-price-format.md),
ADR [0012-fix-tag-enums](../adr/0012-fix-tag-enums.md)
and ADR [0013-order-pool](../adr/0013-order-pool.md)

### Learnings - Enums for the FIX tags:

Now that `format` has been thought through, I wanted to add
the enums for the FIX tags. There is one enum per tag: side
(54), order type (40) and time in force (59) are read from
the client, order status (39) and exec type (150) are only
sent back. However there are things I needed to consider:

- why not use `valueOf` or a `Map<Character, OrderStatus>`?
- why is the wire value a `byte`, and why does it need a
  cast?

For the first, `values()` copies its array on every call and
a map boxes the key and hashes it. An array indexed by the
character is one read and is only allocated once, so the
lookup is a low cost.

For the second, FIX arrives as ASCII bytes, so keeping the
value as a `byte` means there is no conversion on the way in
or out. The cast is there because `'2'` is a `char`, and Java
won't narrow it for a constructor argument.

### Learnings - What should format return?

It can't be a String as this would violate our zero
allocation principle. Returning the number of bytes written
makes more sense, as the encoder owns the buffer that we are
writing to. The longest price is 10 bytes ("99999.9999") and
we allow 11. If there is less room than that, there is an
issue with the encoding buffer and we are in an illegal
state, so we throw an `IllegalStateException`.

I also had to allow zero, as AvgPx is 0 before the first
fill. `format` is to format, single responsibility principle.

### Learnings - Where does the error go?

This is where I had to think about the venue. What happens to
the client if the venue goes down? My first thought was to
send a Logout. It turns out a Logout doesn't cancel resting
orders, so the client would be left blind. It is better to
stay connected and reject new orders with a reason.

I also thought we could accept a cancel while the venue is
down. We can't, because we don't know it is cancelled until
the venue confirms it. The journal tells us which orders to
ask about, but the venue is the one with the truth. And if a
fill turns up late it is still a fill, the order never gets
resent.

Cancel on disconnect will be on, and we will use the
`FileStore` as it is a good balance of durability and
simplicity.

### Learnings - Finishing the Price class:

`format` is now implemented. It splits the price into the
whole part and the fraction, trims the zeros from the right
and writes the digits straight into the buffer. The one to
watch is 100.02, the fraction is 200 and not 0200, so the
leading zero has to be put back.

`compare` and price x quantity are in as well. With the price
and quantity both bounded at 1e9 the most it can be is 10^18,
which fits in a `long`. So if `multiplyExact` ever throws, we
skipped a bound somewhere and that is our bug.

### Learnings - The order and its pool:

The core can't make a new `Order` each time one comes in, as
that would allocate on the hot path. So they are all made at
start-up and reused. However there are things I needed to
consider:

- how do we find a free order without searching for one?
- what if there are none left?
- what if we give the same one back twice?

For the first, we keep a stack of free slot numbers, so it is
one read no matter how full the pool is. If there are none
left we return -1, as a busy client can cause that. Giving
one back twice is our bug, and two live orders would end up
sharing the same object, so that throws.

### Learnings - The transition table:

I thought each cell would hold the next status. It turns out
it can't, a fill on a New order could make it PartiallyFilled
or Filled depending on what is left. So the table only says
if the event is legal or which reject code it gets, and the
method for the event works out the status.

There was also the question of what status an order has
before the venue answers. It can't be New, as that means the
venue has accepted it. So every order now starts as
PendingNew, but the client won't see that until Step 10.

A replace to a quantity of 0 was an interesting one. On an
order with no fills, 0 is equal to CumQty, so by the rule in
ADR 0009 it would have become Filled without a single share
traded. The quantity is now checked first.

For the tests, every cell of the grid is checked against the
one in the ADR. There is also a test that throws random
events at an order and checks the quantities still add up,
and one that follows a single order from start to finish.

### Next Steps:
- Clean up the code.
- Decide which link(s) cancel on disconnect covers, and
  whether `FileStoreSync` is on or off.
- Start on the pre-trade risk checks (Step 2).
