## Devlog - 27-12-2026 - Price format and tag enums

This is linked to ADR [0010-venue-outage-and-recovery](../adr/0010-venue-outage-and-recovery.md),
ADR [0011-price-format](../adr/0011-price-format.md)
and ADR [0012-fix-tag-enums](../adr/0012-fix-tag-enums.md)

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

### Next Steps:
- Implement `format`.
- Decide which link(s) cancel on disconnect covers, and
  whether `FileStoreSync` is on or off.
- Impl the transition table.
