# Rubidium design

How Rubidium is meant to work, and why. This describes the design,
not finished code: see the README for what exists today.

## 1. Purpose

Rubidium is a small, self-contained order-entry gateway in Java 21.
Clients send orders over FIX. A gateway decodes them and passes them
over a single-producer single-consumer ring to a single-threaded core.
The core runs pre-trade risk checks, matches the order against a
simulated venue, journals every input, and sends execution reports
back over FIX. A separate position service receives a drop copy of
every fill, keeps positions in PostgreSQL, and reconciles them against
the journal at end of day.

The point is the engineering of the order path: an explicit order
lifecycle, in-line risk, a deterministic single-writer core, a hot path
that produces no garbage, and latency measured honestly.

## 2. Scope and limits

- One machine. The gateway, core and position service run on one host.
- A simulated venue. The matching book exists so orders have somewhere
  to go and fills are real. It is not the showcase, and it is not a
  model of any real exchange.
- No market data feed. Prices come only from orders and from
  configuration.
- No trading strategy, no real venue connectivity.
- No compliance claim. The risk checks follow the shape of the UK and
  EU rules for algorithmic trading (RTS 6: price collars, order value
  and volume limits, message limits, a kill function). Rubidium does
  not claim to meet them.

## 3. Architecture

```
  QuickFIX/J test client(s)        loadgen (open model, HdrHistogram)
          | FIX 4.4 over TCP              | FIX 4.4 over TCP
          v                               v
  +---------------------------------------------------------------+
  | fix-gateway JVM                                               |
  |                                                               |
  |  gateway thread: FIX acceptor behind our own interface        |
  |    (QuickFIX/J first, Artio later); decode FIX -> binary      |
  |        |                                                      |
  |        v  SPSC ring (inbound)                                 |
  |  core thread: sequence -> journal -> risk -> match            |
  |        |                                                      |
  |        v  SPSC ring (outbound)                                |
  |  gateway thread: encode execution reports -> FIX              |
  |        |                                                      |
  |        +--> drop-copy publisher (own thread)                  |
  |  admin HTTP: health, metrics, kill switch                     |
  +---------------------------------------------------------------+
          | drop copy (transport: see ADR 0005)
          v
  +---------------------------------------------------------------+
  | position service (Spring Boot)                                |
  |  consume fills -> positions and average cost in PostgreSQL    |
  |  end-of-day job: rebuild from journal, compare, report breaks |
  +---------------------------------------------------------------+
```

| Module | Contents |
|---|---|
| `model` | Fixed-point price helper, order and execution enums, binary message flyweights |
| `risk` | Pre-trade risk limits, per-account risk state, the checks |
| `core` | Order state machine, simulated venue, core loop, journal |
| `fix-gateway` | FIX acceptor behind our own interface, FIX to binary codec, ring wiring, admin HTTP, drop-copy publisher, `main` |
| `position` | Position service, database migrations, end-of-day reconciliation |
| `loadgen` | Open-model load generator and latency histograms |
| `bench` | JMH benchmarks for the hot path |
| `acceptance` | End-to-end tests that drive the gateway over FIX |

Dependencies run one way: `risk` uses `model`, `core` uses `risk`, and
`fix-gateway` uses `core`. Risk runs inside the core loop, so the core
calls risk and never the reverse.

## 4. Threads

- **Gateway thread(s):** the FIX engine's threads. They decode inbound
  FIX into fixed-layout binary messages and encode execution reports
  back to FIX.
- **Core thread:** the only thread that reads or writes order state,
  risk state and the book.
- **Drop-copy thread:** reads fills and sends them to the position
  service. It never touches core state.
- **Admin threads:** serve health and metrics. Commands such as the
  kill switch are not applied directly: they go onto the inbound ring
  like any other input, so they are sequenced and journaled.

## 5. The order lifecycle

An order moves through explicit states: pending new, new, partially
filled, filled, cancelled, rejected, and pending cancel or pending
replace while a change is in progress. Each transition produces a FIX
execution report (`35=8`) with its order status and execution type.

The state machine is a table of allowed transitions. The rules that
matter: a filled order cannot be cancelled; a replace that reduces
quantity below what is already filled is rejected; and for a live
order, cumulative quantity plus leaves quantity equals order quantity.
On the hot path, events return a result or a reject reason instead of
throwing exceptions.

## 6. Pre-trade risk

Every order passes through risk on the core thread before it reaches
the simulated venue. Per client account:

- maximum order quantity and notional value;
- a price collar: reject a limit price more than N ticks from a
  reference price;
- a position limit on the projected position (current position plus
  open buys, minus open sells, plus this order);
- a message-rate throttle (token bucket);
- a kill switch that rejects new orders for an account and cancels its
  resting orders.

Cheap stateless checks run first and stateful ones last. Every check
is allocation-free.

**The collar's reference price.** Rubidium has no market data, and a
collar measured against the simulated venue's own mid would be
circular: the orders being checked set the price they are checked
against. The default is therefore a **static reference price per symbol
from configuration**. Using the venue's last trade is an option. The
limitation is stated plainly: a static reference does not move with
the market.

## 7. Determinism and the journal

One thread owns all trading state, so no locks are needed and the
output depends only on the order of inputs. Every input is stamped
with a sequence number and appended to the journal before it is
processed. Replaying the journal therefore reproduces every output
exactly, which is what makes an incident debuggable from a recording.
This is the LMAX architecture.

The test of it: run a recorded input file through the core twice, and
through a journal replay. All three output streams must be byte for
byte identical.

## 8. The ring

The gateway and the core hand messages over through pre-allocated
single-producer single-consumer rings, one in each direction. Two
options are open (ADR 0006): Agrona's `OneToOneRingBuffer`, or our own
ring, proved correct with JCStress and benchmarked against Agrona's
with JMH. Running JCStress on Agrona's ring would test Agrona, not this
project, so JCStress applies only to our own ring.

What makes such a ring work: producer and consumer counters on
separate cache lines, so there is no false sharing; release and
acquire ordering, so writes become visible in the right order; and a
buffer allocated once, so nothing is allocated per message.

## 9. The zero-GC boundary

The claim is scoped to the **core thread**: risk, matching and the
journal. In steady state that code allocates nothing.

The gateway is **outside** the claim while it uses QuickFIX/J, which
allocates per message. It comes inside the boundary only once Artio
replaces it. An honest boundary is easier to defend than an overclaim.

How it is shown: GC is JVM-wide, so while QuickFIX/J runs in the same
JVM its garbage will still cause collections in a full-gateway run.
Until Artio is in, the evidence is a JFR allocation profile with no
allocation in core-thread frames, and a GC log with no collections
after warm-up from the core loop run on its own (driven through the
inbound ring, with no FIX). Once Artio is in, the full-gateway GC log
is the evidence.

How the core stays allocation-free: flyweights over direct buffers
instead of message objects; pooled order objects; primitive-keyed
collections, so no boxing; prices as fixed-point `long` values, never
`double` or `BigDecimal`; and no capturing lambdas, string building,
logging or iterators on the hot path.

## 10. Measurement method

- Timestamps with `System.nanoTime()` at fixed points: intended send,
  FIX decoded, pushed to the ring, popped by the core, risk and match
  done, execution report encoded, reply received.
- Percentiles (median, 99th, 99.9th, maximum) from HdrHistogram, never
  an average.
- An open-model load generator that sends on a fixed schedule and
  measures from the intended send time, so stalls are counted rather
  than hidden (coordinated omission).
- A stated warm-up, run length, rate, hardware, operating system, JVM
  flags and any core pinning.

**Headline numbers are the per-hop figures and zero GC on the core
thread.** End-to-end figures include FIX text parsing over loopback
and will be tens of microseconds; they are reported as context, not as
the headline.

## 11. Drop copy and reconciliation

The drop copy is a copy of every execution report sent to a consumer
that is not on the trading path. The position service records each
fill idempotently by execution ID, so a replayed fill is not counted
twice, and keeps position, average cost and realised profit and loss
per account and symbol.

At end of day it rebuilds positions from the journal and compares them
with the database. Every difference is a break, reported with the
order IDs involved. The reconciliation is tested with injected breaks:
a deleted fill and a duplicated fill must both be caught.

## 12. Java version

Java 21, a long-term-support release that the libraries in this design
support. Java 25 is also a long-term-support release; it will be
revisited after v0.2 if Artio supports it.
