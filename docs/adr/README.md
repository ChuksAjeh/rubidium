# Architecture decision records

One record per significant decision. Copy
[`0000-template.md`](0000-template.md) for a new one. The stubs below
are the decisions the design plan names; each is written when its step
is reached, before the code.

| Record | Plan step | Status |
|---|---|---|
| [0001. Single-writer core](0001-single-writer-core.md) | 4 | Proposed |
| [0002. Fixed-point prices](0002-fixed-point-prices.md) | 1 | Accepted |
| [0003. Binary message layout](0003-binary-message-layout.md) | 4 | Proposed |
| [0004. Journal format](0004-journal-format.md) | 4 | Proposed |
| [0005. The ring's design: padding and memory ordering](0005-ring-design.md) | 4 | Proposed |
| [0006. FIX engine: QuickFIX/J first, then Artio, and the media driver](0006-fix-engine.md) | 5, 7 | Proposed |
| [0007. Kafka drop copy: key, serialisation and delivery guarantee](0007-kafka-drop-copy.md) | 9 | Proposed |
| [0008. The venue's price-level structure](0008-venue-price-levels.md) | 3 | Proposed |
| [0009. The order state machine and reject codes](0009-order-state-machine.md) | 1 | Accepted |
| [0010. Venue outage and recovery](0010-venue-outage-and-recovery.md) | 5, 10 | Accepted |
| [0011. Formatting prices](0011-price-format.md) | 1 | Accepted |
| [0012. One enum per FIX tag](0012-fix-tag-enums.md) | 1 | Accepted |
| [0013. The order pool](0013-order-pool.md) | 1 | Accepted |
