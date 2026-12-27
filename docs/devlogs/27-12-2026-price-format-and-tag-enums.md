## Devlog - 27-12-2026 - Price format and tag enums

This is linked to ADR [0010-venue-outage-and-recovery](../adr/0010-venue-outage-and-recovery.md),
ADR [0011-price-format](../adr/0011-price-format.md) and
ADR [0012-fix-tag-enums](../adr/0012-fix-tag-enums.md)

### Learnings - What should format return?

It can't be a String, as this would violate our zero
allocation principle. So it writes into the buffer and
returns the number of bytes it wrote.

Prices are capped at 1e9 scaled, so the longest one is 10
bytes ("99999.9999"). We allow 11 to be safe. If there is
less room than that then something is wrong with our own
encoding buffer, so that is an illegal state and we throw
`IllegalStateException`.

Zero is allowed, because AvgPx is 0 before the first fill.
`format` is there to format, not to decide what a valid
price is.

### Learnings - Where does the error go?

This made me think about the venue, and what the client is
told when it goes down. Some of my first answers were wrong:

- Venue down: I said send a Logout. But a Logout doesn't
  cancel resting orders, so the client is left blind. Stay
  connected and reject new orders with "venue unavailable".
- Cancel while the venue is down: I said accept it. We can't
  say Cancelled until the venue confirms it, so it's a 35=9
  with the last known state.
- Missed fills: the journal tells us which orders to ask
  about, the venue tells us what happened.
- A late fill is still a fill: 150=F, with 39=1 or 39=2.
- A second cancel is a new request with a new 11, and 41
  pointing at the order. The order itself is never resent.
- If the client missed a report, they send a ResendRequest
  and we replay it from our store with 43=Y.

Cancel on disconnect is on, and the store is `FileStore`.

### Learnings - Enums for the FIX tags

Added one enum per tag: side (54), order type (40) and time
in force (59) are read from the client, order status (39) and
exec type (150) are only sent. The ones we read look up the
character in an array, which is a single read. `values()`
copies its array on every call and a map boxes and hashes the
key.

### Next Steps:
- Implement `format`.
- Decide which link(s) cancel on disconnect covers, and
  whether `FileStoreSync` is on or off.
- Impl the transition table.
