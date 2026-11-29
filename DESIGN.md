# Rubidium design

How Rubidium is meant to work, and why. This describes the design,
not finished code: see the README for what exists today.

## 1. Purpose

Rubidium is a small, self-contained order-entry gateway in Java 21.
Clients send orders over FIX. A gateway decodes them and passes them
over a lock-free single-producer single-consumer ring to a
single-threaded core. The core runs pre-trade risk checks, matches the
order against a simulated venue, journals every input, and sends
execution reports back over FIX. Every execution is also published to
Kafka as a drop copy. A separate position service consumes it, keeps
positions in PostgreSQL, and reconciles them against the journal at
end of day.

The point is the engineering of the order path: an explicit order
lifecycle, in-line risk, a deterministic single-writer core, a hot path
that produces no garbage, and latency measured honestly.

## 2. Scope and limits

- **One machine.** The gateway, Kafka, the position service and
  PostgreSQL run on one host.
- **A simulated venue.** Real brokers do not contain an exchange.
  Rubidium plays the broker and, for convenience, the exchange: a
  simple book on the core thread keeps the project small and fully
  deterministic. It is not a model of any real exchange.
- **No market data feed.** A gateway's input is client orders, not
  market data.
- **No trading strategy and no real venue connectivity.**
- **No compliance claim.** The risk checks follow the shape of the UK
  and EU rules for algorithmic trading (RTS 6: price collars, order
  value and volume limits, message limits, a kill function). Rubidium
  does not claim to meet them.

## 3. Where the orders come from

Real client order flow is never published. Rubidium uses two
**order sources**, both in `loadgen`'s `orderflow` package, and
`loadgen` sends whatever a source produces over FIX on a schedule:

| Source | Data | Gives | Limits |
|---|---|---|---|
| `SyntheticSource` | A seeded random generator and the config file | Any rate, any edge case, exactly repeatable | Made up, and smoother than real markets |
| `LobsterReplaySource` | LOBSTER's free sample of Nasdaq order events (CSV) | Real adds and cancels, real timing, the real cancel-heavy mix | The whole exchange's flow, not one broker's clients, so accounts are assigned synthetically. Recorded executions are not replayed: the simulated venue makes its own |

Downloaded data stays out of the repository (see `data/README.md`).
The config file (YAML) holds the instruments, a reference price per
instrument, and the accounts with their risk limits.

**Tests are separate from both sources.** Acceptance tests send exact,
hand-written orders, because a test must hit, say, the notional limit
exactly. Real data is for load and realism; tests are for correctness.
They use two clients: **QuickFIX/J** for well-formed FIX, and a small
**raw FIX test client** that writes hand-built bytes to a socket for the
negative cases a good FIX engine refuses to send (a bad checksum, an
unknown message type, a missing tag, a duplicate client order ID, a
sequence number that is too low, a heartbeat timeout).

## 4. Architecture

```
   acceptance tests                 loadgen (any order source)
   (QuickFIX/J + raw FIX client)          |
            | FIX over TCP                | FIX over TCP
            v                             v
  +--------------------------------------------------------------+
  | fix-gateway JVM                                              |
  |   FIX engine threads: QuickFIX/J, then Artio                 |
  |        | inbound ring               ^ outbound ring          |
  |        v                            |                        |
  |   core thread: sequence > journal > risk > simulated venue   |
  |        +--> journal file (disk)                              |
  |   drop-copy thread: Kafka producer                           |
  |   admin HTTP: health, counters, kill switch (via the ring)   |
  +--------------------------------------------------------------+
            | drop copy: Kafka topic, keyed by account
            v
  +--------------------------------------------------------------+
  | position JVM (Spring Boot)                                   |
  |   Kafka consumer: fills -> positions in PostgreSQL           |
  |   end of day: rebuild from the journal file, compare, report |
  +--------------------------------------------------------------+
```

| Module | Contents |
|---|---|
| `model` | `Price`, enums for side, order type, status and reject reasons, binary message flyweights |
| `risk` | Per-account limits and state, one check per rule, a `RiskEngine` that returns pass or a reject code |
| `core` | `Order` and the state machine, our own SPSC ring, the simulated venue, `CoreLoop`, the journal writer and reader |
| `fix-gateway` | Our own `Gateway` interface, the QuickFIX/J and Artio adapters, FIX-to-binary mapping, the Kafka drop-copy publisher, admin HTTP, `main` |
| `position` | Spring Boot service: Kafka consumer, Flyway migrations, positions and average cost, end-of-day reconciliation, REST |
| `loadgen` | FIX client sessions, the `orderflow` sources, the open-model scheduler, HdrHistogram output |
| `bench` | JMH benchmarks, and the JCStress tests for our ring |
| `acceptance` | End-to-end tests over FIX, run through Maven Failsafe |

Dependencies run one way: `model` <- `risk` <- `core` <- `fix-gateway`.
`position` uses `core` only for `JournalReader`; `loadgen` uses `model`
and reaches the gateway only over the network. There is no framework on
the hot path, and Spring Boot on the cold path, where each fill is
handled once and correctness matters more than microseconds.

## 5. Threads

- **FIX engine threads** read and write sockets, and decode inbound FIX
  into fixed-layout binary messages.
- **The core thread** is the only thread that touches order state, risk
  state, the venue and the journal.
- **The drop-copy thread** reads execution reports and sends them to
  Kafka. The core thread never waits for it.
- **Admin threads** serve health and counters. They never touch core
  state: the kill switch goes through the inbound ring as a message, so
  it is sequenced, journaled and replayed like any other input.

## 6. The order lifecycle

An order moves through explicit states: pending new, new, partially
filled, filled, cancelled, rejected, and pending cancel or pending
replace while a change is in progress. Each transition produces a FIX
execution report (`35=8`). The state machine is a table of allowed
transitions. A filled order cannot be cancelled; a replace below the
filled quantity is rejected; and for a live order, cumulative quantity
plus leaves quantity equals order quantity. Events return a result or a
reject code instead of throwing.

## 7. Pre-trade risk

Every order passes through risk on the core thread before it reaches
the venue. Per account: maximum order quantity and notional; a price
collar against a **static reference price per symbol** from the config
(a collar against the venue's own prices would be circular, because the
orders being checked set them); a limit on projected position; a
token-bucket message throttle; and a kill switch that rejects new
orders and cancels resting ones. Cheap checks run first. Every check is
allocation-free.

## 8. The journal

The journal is an append-only file. The core thread writes every input
to it, with a sequence number, before acting on it. It holds inputs,
not outputs, because a deterministic core can always recompute outputs.
It has four purposes:

1. **Recovery.** Replaying it rebuilds open orders, risk state and the
   book.
2. **Determinism testing.** A recorded input run twice, and a journal
   replay, must give byte-identical outputs. A recorded journal is kept
   in the repository as a regression test: its replayed output must not
   change unless the change is intended.
3. **Debugging.** An incident can be replayed on a laptop, step by step.
4. **An independent record for reconciliation.** The position service
   rebuilds positions from it and compares them with what the drop copy
   built.

This is the design LMAX published for its exchange.

## 9. The ring

The gateway and the core hand messages over through two pre-allocated
SPSC rings, one each way. **The ring is our own**, in `core`: fixed
capacity, producer and consumer counters padded onto separate cache
lines against false sharing, `VarHandle` release and acquire ordering,
and no allocation per message. Ordinary tests rarely hit memory-ordering
races, so it is proved with **JCStress** in `bench`, and benchmarked
with **JMH** against Agrona's `OneToOneRingBuffer`.

## 10. The FIX engine

The gateway sits behind our own `Gateway` interface, so the core never
sees FIX and the engine can be swapped by touching only `fix-gateway`.
**QuickFIX/J** comes first: mature, well documented, and quick to get
orders flowing. It allocates per message. **Artio** then replaces it as
the acceptor. Artio's codecs are flyweights, and its authors design it
to be garbage-free in steady state; it runs over Aeron, with a media driver embedded in the
gateway process. The acceptance tests run unchanged against both, and
still use QuickFIX/J as the client, which makes them an independent
check once Artio is the acceptor.

## 11. The zero-GC boundary

GC is JVM-wide, so the evidence is gathered in two stages:

1. **The core thread** (risk, venue, journal), while QuickFIX/J is the
   acceptor. A core-only driver feeds pre-encoded messages through the
   inbound ring with no FIX. Evidence: a JFR profile with no allocation
   in core-thread frames, a GC log with no collections after warm-up,
   and a CI job that fails if the core allocates.
2. **The whole gateway**, once Artio is in: a full-gateway steady-state
   run with GC logging and a JFR allocation profile.

The core stays allocation-free through flyweights over direct buffers,
pooled orders, primitive-keyed collections, fixed-point `long` prices,
and no capturing lambdas, string building, logging or iterators on the
hot path.

## 12. Measurement method

- `System.nanoTime()` at fixed points from intended send (t0) to reply
  received (t6).
- Percentiles (p50, p99, p99.9, maximum) from HdrHistogram, never an
  average.
- An open-model load generator that measures from the intended send
  time, so stalls are counted (coordinated omission).
- Runs with both order sources, each labelled with its source and
  pacing, with the warm-up, length, rate, hardware, OS, JVM flags and
  any core pinning stated.

**Per-hop figures are the headline.** End-to-end figures include FIX
text parsing over loopback, will be tens of microseconds, and are
reported as context.

## 13. Drop copy and reconciliation

The drop-copy thread publishes every execution report to a **Kafka
topic keyed by account**, so each account's fills stay in order within
a partition. Kafka gives a durable, replayable log that more than one
consumer can read, off the hot path. Delivery is assumed to be at
least once, so the position service records each fill idempotently by execution ID, and
keeps position, average cost and realised profit and loss per account
and symbol. The key, the serialisation and the delivery guarantee are
recorded in ADR 0007.

At end of day it rebuilds positions from the journal and compares them
with the database. Every difference is a break, reported with the
order IDs involved. The tests inject breaks (a deleted fill row and a
duplicated message) and restart the consumer mid-run, and must show no
lost or double-counted fills.

## 14. Java version

Java 21, a long-term-support release that every library in this design
supports. Java 25 is also a long-term-support release; Java 21 is
enough for everything here.
