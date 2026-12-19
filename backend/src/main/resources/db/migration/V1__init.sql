CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "vector";

CREATE TABLE stores (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_domain VARCHAR(255) NOT NULL UNIQUE,
    shopify_access_token_enc TEXT,
    shopify_webhook_secret_enc TEXT,
    courier_webhook_secret_enc TEXT,
    whatsapp_webhook_secret_enc TEXT,
    razorpay_webhook_secret_enc TEXT,
    discount_cap_pct NUMERIC(5,2) NOT NULL DEFAULT 10.00,
    max_messages_per_customer INT NOT NULL DEFAULT 3,
    trust_dial VARCHAR(32) NOT NULL DEFAULT 'balanced',
    kill_switch BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    store_id UUID NOT NULL REFERENCES stores(id),
    external_order_id VARCHAR(128) NOT NULL,
    state VARCHAR(32) NOT NULL,
    ndr_sub_state VARCHAR(64),
    last_event_seq BIGINT NOT NULL DEFAULT 0,
    last_event_at TIMESTAMPTZ,
    is_cod BOOLEAN NOT NULL DEFAULT TRUE,
    cod_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
    is_first_time_buyer BOOLEAN NOT NULL DEFAULT FALSE,
    address_text TEXT NOT NULL DEFAULT '',
    pincode VARCHAR(16),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (store_id, external_order_id)
);

CREATE TABLE order_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    store_id UUID,
    source VARCHAR(32) NOT NULL,
    topic VARCHAR(128) NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    raw_payload TEXT NOT NULL,
    headers_json TEXT,
    event_timestamp TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ,
    UNIQUE (source, idempotency_key)
);

CREATE TABLE outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload TEXT NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    attempts INT NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ
);

CREATE INDEX idx_outbox_unpublished ON outbox (published, created_at) WHERE published = FALSE;

CREATE TABLE decisions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id),
    risk_probability NUMERIC(5,4) NOT NULL,
    risk_band VARCHAR(16) NOT NULL,
    recommended_action VARCHAR(64) NOT NULL,
    reasons_json TEXT NOT NULL,
    model_version VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE actions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders(id),
    decision_id UUID REFERENCES decisions(id),
    action_type VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE holdout_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL UNIQUE REFERENCES orders(id),
    is_holdout BOOLEAN NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE webhook_endpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    store_id UUID NOT NULL REFERENCES stores(id),
    url TEXT NOT NULL,
    signing_secret_enc TEXT NOT NULL,
    events_csv TEXT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE webhook_deliveries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    endpoint_id UUID NOT NULL REFERENCES webhook_endpoints(id),
    event_type VARCHAR(128) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    last_status_code INT,
    last_error TEXT,
    next_retry_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
