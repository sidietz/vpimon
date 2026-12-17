-- Incremental migration: Normalized tariff_table, tariff_entry, tariff_step schema
BEGIN;

CREATE TABLE IF NOT EXISTS tariff_table (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    table_code TEXT NOT NULL UNIQUE,
    profile TEXT NOT NULL,
    name TEXT NOT NULL,
    region TEXT NOT NULL,
    country_code TEXT NOT NULL DEFAULT 'DE' CHECK (country_code ~ '^[A-Z]{2}$'),
    currency TEXT NOT NULL DEFAULT 'EUR',
    salary_period TEXT NOT NULL DEFAULT 'MONTHLY' CHECK (salary_period IN ('ANNUAL', 'MONTHLY')),
    additional_compensation_type TEXT NOT NULL DEFAULT 'EXTRA_MONTHS'
        CHECK (additional_compensation_type IN ('NONE', 'FIXED_ANNUAL_EUR', 'PERCENT_OF_BASE', 'EXTRA_MONTHS')),
    additional_compensation_value NUMERIC(12, 2) NOT NULL DEFAULT 1.00 CHECK (additional_compensation_value >= 0),
    additional_compensation_label TEXT,
    source TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS tariff_entry (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    table_id UUID NOT NULL REFERENCES tariff_table(id) ON DELETE CASCADE,
    pay_group TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    CONSTRAINT uq_tariff_entry_table_group UNIQUE (table_id, pay_group)
);

CREATE INDEX IF NOT EXISTS idx_tariff_entry_table_sort
    ON tariff_entry (table_id, sort_order);

CREATE TABLE IF NOT EXISTS tariff_step (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    entry_id UUID NOT NULL REFERENCES tariff_entry(id) ON DELETE CASCADE,
    step TEXT NOT NULL,
    sort_order INTEGER NOT NULL,
    effective_date DATE NOT NULL,
    valid_until DATE,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    CONSTRAINT uq_tariff_step_entry_step_date UNIQUE (entry_id, step, effective_date)
);

CREATE INDEX IF NOT EXISTS idx_tariff_step_entry_sort
    ON tariff_step (entry_id, sort_order, effective_date);

COMMIT;
