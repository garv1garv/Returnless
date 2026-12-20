CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash TEXT NOT NULL,
    store_id UUID NOT NULL REFERENCES stores(id),
    role VARCHAR(32) NOT NULL DEFAULT 'SELLER',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
