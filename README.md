# Rubidium

A FIX order gateway in Java 21, with in-line pre-trade risk,
a single-writer core, its own lock-free ring and a garbage-free hot
path. Every fill is published to Kafka as a drop copy, and a position
service reconciles positions against the journal at end of day.

A sister project to [Caesium](https://github.com/ChuksAjeh/caesium),
my C++20 trading-stack project.

**Scope:** one machine and a simulated venue. Orders come from
synthetic flow and a replay of LOBSTER's Nasdaq sample, not real
clients. No market data feed, no real venue connectivity, and no claim
of regulatory compliance. The full design is in [DESIGN.md](DESIGN.md).

## Status

**Design.** There is no gateway code yet. This repository holds
the plan, the module layout, and an empty Java 21 Maven build
with CI, ready for the first module and its tests.

## What it will show

Nothing below has been measured or built yet. Each row changes from
*pending* to a result, with its method, when it exists.

| Result | Evidence | Status |
|---|---|---|
| Order lifecycle | Acceptance tests over FIX: every state, every reject reason, reconnect and resend, plus negative tests from a raw FIX client | *pending* |
| Pre-trade risk | One test per limit at its threshold; the kill switch cancels all resting orders and is journaled | *pending* |
| Determinism | The same input twice, plus a journal replay, give byte-identical outputs; a recorded journal kept as a regression test | *pending* |
| Our own SPSC ring | JCStress tests passing; JMH comparison with Agrona's `OneToOneRingBuffer` | *pending* |
| Zero GC | Core thread first (QuickFIX/J outside the claim), then the whole gateway once Artio is in: JFR profiles with no hot-path allocation, GC logs with no collections after warm-up, a CI job that fails on a collection | *pending* |
| Latency | Synthetic and LOBSTER runs; per-hop p50, p99 and p99.9 as the headline, end to end as context, at stated rates from an open-model generator, with the method | *pending* |
| Kafka drop copy, positions and reconciliation | A consumer restart with no lost or double-counted fills; an end-of-day report with zero breaks on a clean run, and injected breaks caught | *pending* |
| Operability | Metrics, admin endpoint, runbook, decision records, one-command start | *pending* |

## Architecture

```
   acceptance tests                 loadgen (synthetic or LOBSTER)
   (QuickFIX/J + raw FIX client)          |
            | FIX over TCP                | FIX over TCP
            v                             v
  +--------------------------------------------------------------+
  | fix-gateway JVM                                              |
  |   FIX acceptor: QuickFIX/J first, then Artio                 |
  |        | inbound ring               ^ outbound ring          |
  |        v                            |                        |
  |   core thread: sequence > journal > risk > simulated venue   |
  |        +--> journal file (disk)                              |
  |   drop-copy thread: Kafka producer                           |
  +--------------------------------------------------------------+
            | drop copy: Kafka topic, keyed by account
            v
  +--------------------------------------------------------------+
  | position service (Spring Boot)                               |
  |   fills -> positions in PostgreSQL                           |
  |   end of day: rebuild from the journal, compare, report      |
  +--------------------------------------------------------------+
```

One thread, the core thread, owns all order, risk and book state.
Every input is journaled before it is processed, so replaying the
journal reproduces every output. See [DESIGN.md](DESIGN.md) for the
order sources, threads, order lifecycle, risk checks, journal, ring,
zero-GC boundary and measurement method.

## Planned modules

Each top-level folder is its own Maven module:

| Module        | Purpose                                                        | Status  |
|---------------|----------------------------------------------------------------|---------|
| `model`       | Shared types: fixed-point prices, order and execution enums, binary message flyweights | Planned |
| `risk`        | Pre-trade risk checks, run in-line on the core thread          | Planned |
| `core`        | Order state machine, our own SPSC ring, simulated venue, core loop, journal | Planned |
| `fix-gateway` | FIX acceptor behind our own interface (QuickFIX/J, then Artio), admin HTTP, Kafka drop-copy publisher | Planned |
| `position`    | Spring Boot service: Kafka consumer, positions in PostgreSQL, end-of-day reconciliation | Planned |
| `loadgen`     | Open-model load generator; order sources in its `orderflow` package | Planned |
| `bench`       | JMH benchmarks, and JCStress tests for the ring                | Planned |
| `acceptance`  | End-to-end tests over FIX, including a raw FIX client for negative tests | Planned |

Dependencies run one way. An arrow means "depends on":

```
risk -> model
core -> risk          (risk runs in-line on the core thread)
fix-gateway -> core   (the gateway owns main and the ring wiring)
position -> core      (JournalReader only, for reconciliation)
loadgen -> model      (message types; reaches the gateway over FIX)
bench -> core
acceptance -> fix-gateway   (test scope)
```

The acceptance tests live in their own module and run in the
integration-test phase (Failsafe), so tests that drive the gateway
over FIX never mix with the gateway's own unit tests.

LOBSTER files go in [`data/`](data/README.md), which Git ignores.

## Tech stack

- **Java 21**, built with **Maven** (the Maven Wrapper is included,
  so only a JDK needs installing)
- **JUnit 6** for tests
- Shared build settings live in the parent [`pom.xml`](pom.xml):
  Java 21, JUnit, pinned plugin versions, and compiler warnings
  treated as errors. `bench` is the one exception: it does not fail
  on warnings, because JMH and JCStress generate code that does not
  pass the strict lint (see [`bench/pom.xml`](bench/pom.xml)).
- **JCStress** is set up in `bench`, with no tests yet. Its tests run
  from a separate jar, not during `./mvnw verify`.

## Building

```bash
./mvnw verify
```

CI runs the same command on every push and pull request.

## Design notes and devlogs

- [DESIGN.md](DESIGN.md): how Rubidium is meant to work, and why.
- [Decision records](docs/adr/): one per significant choice.
- [Devlogs](docs/devlogs/): dated learnings, named
  `yyyy-mm-dd-topic.md` so they sort in date order.

## AI disclosure

The Java in this repository is written by me. For this project,
AI has been used for the following:

- Scaffolding: the Maven build (including the JMH and JCStress
  set-up in `bench`), the CI workflow, this README and the module
  READMEs, `data/README.md`, and the devlog and decision-record
  templates and stubs
- Drafting DESIGN.md from my own design plan
- Checking the project structure
- As a rubber duck, alongside the documentation
