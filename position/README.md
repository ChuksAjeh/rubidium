# Position

Planned. The Spring Boot middle-office service: a Kafka consumer for the drop copy, fills and positions tables with Flyway migrations, position and average-cost logic, the end-of-day reconciliation job, and REST controllers. It depends on `core` only for `JournalReader`, and does not use QuickFIX/J.
