# Returnless

> "When an Indian online shop ships a COD order and the customer refuses it or can't be reached, the seller pays shipping twice. Returnless spots risky orders before shipping, fixes bad addresses, and talks to customers on WhatsApp to save the delivery. Customer data never leaves the seller's own servers."

## Status
- **Phase 1 (Foundation & Webhooks)**: Complete
- **Phase 2 (ML Risk Model & Decision Policy)**: Planned
- **Phase 3 (Address Intelligence & LLM Layer)**: Planned
- **Phase 4 (Evals, Reliability & Polish)**: Planned

## Honest Results Disclaimer
All datasets, benchmarks, and metrics in this repository are generated on **synthetic data** unless real seller data is explicitly added. No metrics are invented.

## Quickstart (One Command)
```bash
cp .env.example .env
docker compose -f infra/docker-compose.yml up --build
```

Services:
- Backend API & Swagger UI: `http://localhost:8080/swagger-ui.html`
- ML Service stub: `http://localhost:8000/docs`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3000` (default: `admin` / `admin`)
- Redpanda (Kafka): `localhost:9092` (external) / `redpanda:29092` (internal)
- Postgres (+pgvector): `localhost:5432`
- Redis: `localhost:6379`

## Monorepo Layout
- `/backend` — Spring Boot 3 core (webhooks, API, state machine, outbox, Kafka workers)
- `/ml-service` — FastAPI service (`/score`, `/address/analyze`, `/intent`)
- `/llm-gateway` — LiteLLM config, routing rules, PII redaction middleware (Phase 3)
- `/agent` — WhatsApp NDR agent (Phase 3)
- `/data-gen` — Synthetic Indian COD order generator & signed webhook replayer
- `/evals` — Evaluation harness, golden conversations, red-team set (Phase 4)
- `/frontend` — Seller dashboard (Phase 2)
- `/infra` — Docker Compose, Prometheus, Grafana, k6, GitHub Actions
- `/docs` — Architecture diagram, ADRs, postmortems, results
- `/contracts` — Shared OpenAPI specs
