# Load generator

Planned. FIX client sessions, the open-model scheduler and HdrHistogram output. Order sources live in the `orderflow` package: an `OrderSource` interface, a `SyntheticSource` and a `LobsterReplaySource`. LOBSTER files are read from `data/` (see [data/README.md](../data/README.md)) and are never committed.
