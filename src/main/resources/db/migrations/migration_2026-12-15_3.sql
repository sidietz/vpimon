-- Incremental transactional migration: add salary_entry table for US06 salary history & progression

BEGIN;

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

COMMIT;
