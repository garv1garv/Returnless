# Returnless

> **"When an Indian online shop ships a COD order and the customer refuses it or can't be reached, the seller pays shipping twice. Returnless spots risky orders before shipping, fixes bad addresses, and talks to customers on WhatsApp to save the delivery. Customer data never leaves the seller's own servers."**

[![CI](https://img.shields.io/badge/CI-GitHub%20Actions-blue)](#testing--evals)
[![Stack](https://img.shields.io/badge/Stack-Java%2021%20%7C%20Python%203.11%20%7C%20React-indigo)](#tech-stack)
[![License](https://img.shields.io/badge/LLM-100%25%20Self--Hosted-green)](#llm-layer--privacy)

---

## Honest Data Disclaimer
All datasets, model metrics, and dashboard demo rows in this repository were generated and measured on **synthetic data** (`data-gen/generate.py --orders 50000 --seed 42`) unless real seller data is explicitly connected. No metrics are fabricated.

---

## What Returnless Does

1. **Ingests Order & Delivery Events**: Receives signed webhooks from Shopify, courier aggregators (Shiprocket/Delhivery-style), WhatsApp Cloud API, and Razorpay with constant-time HMAC-SHA256 verification, replay protection, and database-level idempotency.
2. **Durable Async Pipeline**: Uses the **Transactional Outbox** pattern in PostgreSQL + Redpanda (Kafka) so worker restarts or broker outages lose zero events.
3. **Predicts RTO Risk Before Shipping**: Scores every Cash-on-Delivery (COD) order using a **time-split LightGBM model** calibrated with **isotonic regression**, outputting `green` / `amber` / `red` risk bands, plain-English SHAP reasons, and recommended actions (`ship`, `whatsapp_confirm`, `prepaid_nudge`).
4. **Honest 10% Holdout**: Randomly holds out 10% of flagged orders (deterministic SHA-256 on `order_id`) with no intervention so sellers can measure true incremental savings.
5. **Indian Address Intelligence**: Staged pipeline that expands abbreviations (`opp`, `nr`, `rd`, `h.no`), extracts house/landmark/pincode, scores deliverability, and flags low-confidence addresses for LLM rescue.
6. **WhatsApp NDR Recovery Agent**: Extracts structured intent from Hindi, Hinglish, and English customer replies and runs a **deterministic state machine** with code-enforced guardrails (discount caps, max messages per customer, opt-out handling, auto-escalation on anger/legal threats).
7. **Multi-Seller Control Tower**: React + TypeScript dashboard with Light/Dark mode, Seller & Server Head (Admin) BCrypt+JWT login, one-click copyable webhook URLs, live score/address/intent testers, Trust Dial, and Kill Switch.

---

## Architecture

```mermaid
flowchart LR
    subgraph Sources["Inbound Webhooks"]
        S["Shopify"]
        C["Courier"]
        W["WhatsApp"]
        R["Razorpay"]
    end

    subgraph Backend["Spring Boot Core (/backend)"]
        WH["WebhookController\n(HMAC + Replay + <=256KB)"]
        DB[("PostgreSQL + pgvector\nusers, stores, orders,\norder_events, outbox,\ndecisions, actions, holdouts")]
        PUB["OutboxPublisher"]
        CON["OrderEventConsumer"]
        API["Public /v1 REST API\n(BCrypt + JWT / API Key)"]
    end

    subgraph Messaging["Redpanda (Kafka)"]
        T["order-events"]
        DLQ["order-events.dlq"]
    end

    subgraph ML["ML & LLM Layer"]
        MLS["FastAPI /ml-service\n(/score, /address/analyze, /intent)"]
        GW["LiteLLM Gateway\n(:4000 + PII Redactor)"]
        OL["Ollama / vLLM\n(:11434)"]
    end

    UI["React Dashboard\n(:5173)"]

    S & C & W & R --> WH
    WH -->|"1 Tx: event + outbox"| DB
    PUB --> T --> CON --> DB
    CON -->|"max retries"| DLQ
    MLS --> GW --> OL
    UI --> API & MLS
```

---

## Tech Stack

| Layer | Technologies |
|---|---|
| **Backend Core** | Java 21, Spring Boot 3, Spring Security (BCrypt + JWT + API Key), Spring Data JPA, Flyway, PostgreSQL (+ `pgvector`), Redpanda (Kafka), Redis, Resilience4j, springdoc-openapi, JUnit 5, WireMock |
| **ML & NLP** | Python 3.11, FastAPI, Pydantic v2, LightGBM, scikit-learn (Isotonic Calibration), SHAP, pytest |
| **LLM Layer** | LiteLLM Gateway (OpenAI-compatible) -> Ollama (dev) / vLLM (GPU scale), PII redaction middleware |
| **Frontend** | React 18, TypeScript, Vite, Light/Dark CSS Theme |
| **Observability & Infra** | Docker, Docker Compose, Prometheus, Grafana, k6, GitHub Actions |

---

## Monorepo Structure

```text
/backend       Spring Boot core (webhooks, outbox, Kafka consumer, auth, /v1 API)
/ml-service    FastAPI (/score, /address/analyze, /intent) + LightGBM training
/llm-gateway   LiteLLM config (Ollama/vLLM routing) + PII redactor
/agent         Deterministic WhatsApp NDR agent + code guardrails
/data-gen      50k synthetic Indian COD order generator + signed webhook replayer
/evals         Golden conversation regression + red-team prompt-injection suite
/frontend      React + TypeScript seller & admin dashboard
/infra         docker-compose.yml, Prometheus, Grafana, k6 load test
/docs          Architecture, ADRs, results.md, postmortem-001.md, deployment.md
/contracts     Shared OpenAPI spec (ml-service-openapi.yaml)
```

---

## Quickstart (One Command)

1. **Copy environment variables**:
   ```bash
   cp .env.example .env
   ```

2. **Start the full Docker stack** (Postgres, Redpanda, Redis, Backend, ML Service, Prometheus, Grafana, Ollama, LiteLLM):
   ```bash
   docker compose -f infra/docker-compose.yml up -d --build
   ```

3. **Start the Frontend Dashboard**:
   ```bash
   cd frontend
   npm install
   npm run dev
   ```

4. **Open**:
   - **Dashboard**: http://localhost:5173
   - **Backend Swagger UI**: http://localhost:8080/swagger-ui.html
   - **ML Service Docs**: http://localhost:8000/docs
   - **Grafana**: http://localhost:3000 (`admin` / `admin`)
   - **Prometheus**: http://localhost:9090
   - **LiteLLM Gateway**: http://localhost:4000

5. *(Optional)* Pull the local Ollama model:
   ```bash
   docker exec -it returnless-ollama ollama pull qwen2.5:3b-instruct
   ```

---

## Multi-Seller Onboarding & Auth

- **Register / Sign In** on http://localhost:5173 as a **Seller (`SELLER`)** or **Server Head (`ADMIN`)**.
- Each seller receives an isolated `store_id` and a signed JWT.
- Open the **Store Setup** tab to copy your store's dedicated webhook URLs:
  - `POST /webhooks/shopify/{storeId}`
  - `POST /webhooks/courier/{vendor}/{storeId}`
  - `GET|POST /webhooks/whatsapp/{storeId}`
  - `POST /webhooks/razorpay/{storeId}`

---

## Measured Results (Synthetic 50k Orders, Time-Based Split 70/15/15)

| Model | PR-AUC | ROC-AUC | Brier Score | ECE |
|---|---:|---:|---:|---:|
| Naive Baseline (train mean) | `0.3321` | — | `0.2218` | — |
| LightGBM (raw) | `0.4076` | `0.5804` | `0.3129` | `0.2569` |
| **LightGBM (isotonic calibrated)** | **`0.4127`** | **`0.6150`** | **`0.2121`** | **`0.0083`** |

- **Estimated Net Savings**: `₹11,867.60 / 1,000 orders` at the profit-curve optimum.
- Full details: [docs/results.md](docs/results.md) and [docs/postmortem-001.md](docs/postmortem-001.md).

---

## Testing & Evals

```bash
# Python unit, contract, holdout, and red-team evals (9 tests)
python -m pytest data-gen/test_generate.py ml-service/tests/ evals/test_evals.py -v

# Backend JUnit 5 tests (via Docker if mvn is not installed locally)
docker run --rm -v "${PWD}/backend:/app" -w /app maven:3.9-eclipse-temurin-21 mvn test

# Replay 20 signed Shopify webhooks into the live backend
python data-gen/replayer.py --orders data-gen/out/orders.csv --limit 20
```

---

## Documentation & ADRs
- [ADR-001: Transactional Outbox and Idempotency](docs/adr/001-outbox-and-idempotency.md)
- [ADR-002: Time-Based Splits and Pincode Fairness](docs/adr/002-time-based-splits-and-fairness.md)
- [ADR-003: Self-Hosted LLM Routing and Ollama vs vLLM](docs/adr/003-llm-routing-and-ollama-vs-vllm.md)
- [Postmortem-001: Raw LightGBM Miscalibration](docs/postmortem-001.md)
- [Production Deployment & DPDP Guide](docs/deployment.md)

---

## API Reference

| Service | Method & Path | Purpose |
|---|---|---|
| **Webhooks** | `POST /webhooks/shopify/{storeId}` | Shopify order events (HMAC-SHA256 + replay check) |
| **Webhooks** | `POST /webhooks/courier/{vendor}/{storeId}` | Courier status & NDR events |
| **Webhooks** | `GET\|POST /webhooks/whatsapp/{storeId}` | WhatsApp Cloud API verification & replies |
| **Webhooks** | `POST /webhooks/razorpay/{storeId}` | Payment link paid / failed events |
| **Auth** | `POST /v1/auth/register` | Register Seller (`SELLER`) or Server Head (`ADMIN`) |
| **Auth** | `POST /v1/auth/login` | Sign in and receive signed JWT |
| **Public API** | `POST /v1/stores/connect` | Connect store & encrypt tokens at rest |
| **Public API** | `GET /v1/orders` | List orders with risk band, reasons, holdout status |
| **Public API** | `POST /v1/actions/{id}/approve\|reject` | Approve or reject recommended action |
| **Public API** | `GET /v1/reports/weekly` | Weekly treated vs holdout RTO summary |
| **Public API** | `PUT /v1/stores/{id}/policy` | Update Trust Dial, Kill Switch, discount & message caps |
| **ML Service** | `POST /score` | Calibrated RTO risk probability + SHAP reasons |
| **ML Service** | `POST /address/analyze` | Indian address parsing, validation & deliverability score |
| **ML Service** | `POST /intent` | Hindi/Hinglish/English structured intent extraction |

---

## Security & Privacy
- **Zero External LLM Calls**: Self-hosted Ollama (dev) / vLLM (GPU prod) behind LiteLLM.
- **PII Redaction**: Phone numbers, emails, and pincodes are stripped before LLM logging.
- **Encrypted Secrets**: Per-store Shopify tokens and webhook secrets encrypted with AES-256-GCM.
- **Hardened Endpoints**: Constant-time HMAC verification, `<= 256 KB` webhook payload cap, BCrypt password hashing, signed JWTs, and strict security headers (`nosniff`, `DENY`, `CSP`).
