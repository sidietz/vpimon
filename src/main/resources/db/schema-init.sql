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

CREATE TABLE IF NOT EXISTS user_token (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    token_type TEXT NOT NULL CHECK (token_type IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET')),
    token_hash TEXT NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_user_token_user_type
    ON user_token (user_id, token_type);

CREATE TABLE IF NOT EXISTS salary_entry (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    country_code TEXT NOT NULL DEFAULT 'DE' CHECK (country_code ~ '^[A-Z]{2}$'),
    effective_date DATE NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY')),
    label TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_salary_entry_user_date
    ON salary_entry (user_id, effective_date);
