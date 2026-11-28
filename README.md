# Rubidium

A FIX order gateway in Java 21, with in-line pre-trade risk,
a single-writer core and a garbage-free hot path.
Fills flow to a position service that reconciles at end of day.

A sister project to [Caesium](https://github.com/ChuksAjeh/caesium),
my C++20 trading-stack project.

## Status

**Design.** There is no gateway code yet. This repository holds
the plan, the module layout, and an empty Java 21 Maven build
with CI, ready for the first module and its tests.

## Planned modules

Each top-level folder is its own Maven module:

| Module        | Purpose                                                   | Status  |
|---------------|-----------------------------------------------------------|---------|
| `fix-gateway` | FIX sessions and order entry                              | Planned |
| `risk`        | Pre-trade risk checks, run in-line on the order path      | Planned |
| `core`        | The single-writer core that every order event passes through | Planned |
| `position`    | Position service fed by fills, with end-of-day reconciliation | Planned |
| `bench`       | Latency and allocation benchmarks for the hot path        | Planned |

## Tech stack

- **Java 21**, built with **Maven** (the Maven Wrapper is included,
  so only a JDK needs installing)
- **JUnit 6** for tests
- Shared build settings live in the parent [`pom.xml`](pom.xml):
  Java 21, JUnit, pinned plugin versions, and compiler warnings
  treated as errors

## Building

```bash
./mvnw verify
```

CI runs the same command on every push and pull request.

## Devlogs

Learnings will be tracked as dated devlogs in
[`docs/devlogs/`](docs/devlogs/).

## AI disclosure

The Java in this repository is written by me. For this project,
AI has been used for the following:

- Scaffolding: the Maven build, the CI workflow, and this README
- Checking the project structure
- As a rubber duck, alongside the documentation
