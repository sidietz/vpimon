-- Authoritative PostgreSQL 18+ baseline schema for vpimon

CREATE TABLE IF NOT EXISTS vpi_entry (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    country_code TEXT NOT NULL CHECK (country_code ~ '^[A-Z]{2}$'),
    year INTEGER NOT NULL CHECK (year >= 1900 AND year <= 2200),
    month SMALLINT NOT NULL CHECK (month BETWEEN 1 AND 12),
    vpi_value NUMERIC(8, 2),
    mom_change_pct NUMERIC(6, 2),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_vpi_entry_country_year_month UNIQUE (country_code, year, month)
);

CREATE INDEX IF NOT EXISTS idx_vpi_entry_country_year
    ON vpi_entry (country_code, year);

CREATE TABLE IF NOT EXISTS app_user (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    email TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role TEXT NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_app_user_email_lower
    ON app_user (LOWER(email));
