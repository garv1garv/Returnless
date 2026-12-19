# ADR-001: Transactional Outbox and Database-Level Idempotency

- **Status**: Accepted
- **Date**: 2026-12-19
- **Context**: Returnless ingests webhooks from Shopify, courier aggregators, WhatsApp, and Razorpay. Webhooks are at-least-once, can be duplicated in storms, can arrive out of order, and must return `200 OK` quickly so senders do not time out and retry aggressively.
- **Decision**:
  1. **Verify before persisting**: Read the raw request body bytes, verify the HMAC signature in constant time (`MessageDigest.isEqual`), and reject stale timestamps outside the replay window.
  2. **Database-level idempotency**: Insert the raw event into `order_events` with a `UNIQUE (source, idempotency_key)` constraint. Duplicate deliveries trigger a harmless unique-constraint conflict and still return `200 OK`. In-memory deduplication is explicitly rejected because it fails across restarts and multiple replicas.
  3. **Transactional outbox**: In the *same* PostgreSQL transaction that inserts `order_events`, insert an unpublished row into `outbox`. A scheduled `OutboxPublisher` polls unpublished rows and publishes them to Kafka (`order-events`), then marks them published.
  4. **DLQ on poison messages**: The Kafka consumer retries transient failures with backoff and routes messages that exceed max attempts to `order-events.dlq`.
- **Alternatives Considered**:
  - *Publish directly to Kafka inside the webhook controller*: Risks dual-write inconsistency (DB commit succeeds, Kafka publish fails -> lost event; or vice versa).
  - *Process synchronously inside the HTTP handler*: Slow external calls cause webhook timeouts and retry storms.
- **Consequences**:
  - Strong durability: killing either the publisher or consumer mid-flow loses zero events.
  - Slightly higher latency between webhook receipt and order state update (polling interval, default 500ms–1s), which is completely acceptable for async order processing.
  - Requires periodic cleanup/archival of old published outbox rows.
