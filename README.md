# Rubidium

A FIX order gateway in Java 21, with in-line pre-trade risk,
a single-writer core and a garbage-free hot path.
Fills flow to a position service that reconciles at end of day.

A sister project to [Caesium](https://github.com/ChuksAjeh/caesium),
my C++20 trading-stack project.

**Scope:** one machine, a simulated venue, no market data feed, and
no claim of regulatory compliance. The full design is in
[DESIGN.md](DESIGN.md).

## Status

**Design.** There is no gateway code yet. This repository holds
the plan, the module layout, and an empty Java 21 Maven build
with CI, ready for the first module and its tests.

## What it will show

Nothing below has been measured or built yet. Each row changes from
*pending* to a result, with its method, when it exists.

| Result | Evidence | Status |
|---|---|---|
| Zero GC in steady state on the core thread (risk, matching, journal) | JFR profile with no allocation in core-thread frames; GC log with no collections after warm-up from the core loop run on its own | *pending* |
| Per-hop and end-to-end latency percentiles at a stated rate | HdrHistogram output from an open-model load generator, with hardware and JVM flags | *pending* |
| Test counts | Unit, property and FIX acceptance tests, run in CI | *pending* |
| End-of-day reconciliation with zero breaks, and injected breaks caught | Breaks report on a clean run, and on runs with a deleted and a duplicated fill | *pending* |

## Architecture

```
  FIX clients / loadgen
        | FIX 4.4 over TCP
        v
  +-----------------------------------------------------------+
  | fix-gateway: FIX acceptor (QuickFIX/J first, Artio later) |
  |   decode FIX -> binary                                    |
  |        |  SPSC ring                                       |
  |        v                                                  |
  |   core thread: sequence -> journal -> risk -> match       |
  |        |  SPSC ring                                       |
  |        v                                                  |
  |   encode execution reports -> FIX                         |
  |        +--> drop copy                                     |
  +-----------------------------------------------------------+
        |
        v
  position service: positions in PostgreSQL, end-of-day reconciliation
```

One thread, the core thread, owns all order, risk and book state.
Every input is journaled before it is processed, so replaying the
journal reproduces every output. See [DESIGN.md](DESIGN.md) for the
threads, the order lifecycle, the risk checks, the zero-GC boundary
and the measurement method.

## Planned modules

Each top-level folder is its own Maven module:

| Module        | Purpose                                                        | Status  |
|---------------|----------------------------------------------------------------|---------|
| `model`       | Shared types: fixed-point prices, order and execution enums, binary message flyweights | Planned |
| `risk`        | Pre-trade risk checks, run in-line on the order path           | Planned |
| `core`        | The single-writer core that every order event passes through  | Planned |
| `fix-gateway` | FIX sessions and order entry                                   | Planned |
| `position`    | Position service fed by fills, with end-of-day reconciliation | Planned |
| `loadgen`     | Open-model load generator and latency histograms               | Planned |
| `bench`       | Latency and allocation benchmarks for the hot path             | Planned |
| `acceptance`  | End-to-end tests that drive the gateway over FIX               | Planned |

Dependencies run one way. An arrow means "depends on":

```
risk -> model
core -> risk          (risk runs in-line on the core thread)
fix-gateway -> core   (the gateway owns main and the ring wiring)
bench -> core
acceptance -> fix-gateway   (test scope)
```

`position` and `loadgen` stand alone: they talk to the gateway over
the wire. The acceptance tests live in their own module and run in
the integration-test phase (Failsafe), so tests that drive the
gateway over FIX never mix with the gateway's own unit tests.

## Tech stack

- **Java 21**, built with **Maven** (the Maven Wrapper is included,
  so only a JDK needs installing)
- **JUnit 6** for tests
- Shared build settings live in the parent [`pom.xml`](pom.xml):
  Java 21, JUnit, pinned plugin versions, and compiler warnings
  treated as errors. `bench` is the one exception: it does not fail
  on warnings, because JMH generates code that does not pass the
  strict lint (see [`bench/pom.xml`](bench/pom.xml)).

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

- Scaffolding: the Maven build, the CI workflow, this README, and the
  devlog and decision-record templates
- Drafting DESIGN.md from my own design plan
- Checking the project structure
- As a rubber duck, alongside the documentation
