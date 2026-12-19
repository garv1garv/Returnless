# Returnless Architecture (Phase 1)

```mermaid
flowchart LR
    subgraph Sources["Inbound Webhook Sources"]
        S["Shopify"]
        C["Courier Aggregator"]
        W["WhatsApp Cloud API"]
        R["Razorpay"]
    end

    subgraph Backend["Spring Boot Core (/backend)"]
        WH["Webhook Controllers\n(Raw Body + HMAC + Replay Check)"]
        DB[("PostgreSQL + pgvector\norder_events (unique key)\noutbox, orders, decisions, actions")]
        PUB["OutboxPublisher\n(scheduled)"]
        CON["OrderEventConsumer\n(retry + backoff)"]
        SM["OrderStateMachine\n(valid transitions + seq/ts)"]
        RISK["RulesRiskEvaluator\n(Phase 1 placeholder)"]
        REC["ReconciliationJob"]
    end

    subgraph Messaging["Redpanda (Kafka)"]
        T["topic: order-events"]
        DLQ["topic: order-events.dlq"]
    end

    ML["ML Service Stub\n(FastAPI /ml-service)"]
    OBS["Prometheus + Grafana"]

    S & C & W & R -->|"POST signed JSON"| WH
    WH -->|"1 Tx: insert raw event + outbox"| DB
    WH -->|"200 OK fast"| Sources
    PUB -->|"poll unpublished"| DB
    PUB -->|"publish"| T
    T --> CON
    CON --> SM
    SM --> RISK
    RISK --> DB
    CON -->|"max retries exceeded"| DLQ
    REC -->|"Resilience4j poll"| S & C
    RISK -.->|"Phase 2"| ML
    Backend --> OBS
    ML --> OBS
```
