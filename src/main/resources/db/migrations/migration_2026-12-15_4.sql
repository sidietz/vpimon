-- Incremental migration: US10 Salary Profile Comparison tables
BEGIN;

CREATE TABLE IF NOT EXISTS salary_profile (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    profile_kind TEXT NOT NULL CHECK (profile_kind IN ('SCHEDULE', 'FORMULA')),
    scope TEXT NOT NULL CHECK (scope IN ('SYSTEM_WIDE', 'USER_DEFINED')),
    user_id UUID REFERENCES app_user(id) ON DELETE CASCADE,
    country_code TEXT NOT NULL DEFAULT 'DE' CHECK (country_code ~ '^[A-Z]{2}$'),
    code TEXT,
    name TEXT NOT NULL,
    description TEXT,
    additional_compensation_type TEXT NOT NULL DEFAULT 'EXTRA_MONTHS'
        CHECK (additional_compensation_type IN ('NONE', 'FIXED_ANNUAL_EUR', 'PERCENT_OF_BASE', 'EXTRA_MONTHS')),
    additional_compensation_value NUMERIC(12, 2) NOT NULL DEFAULT 1.00 CHECK (additional_compensation_value >= 0),
    additional_compensation_label TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT chk_salary_profile_scope_owner CHECK (
        (scope = 'SYSTEM_WIDE' AND user_id IS NULL)
        OR (scope = 'USER_DEFINED' AND user_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_salary_profile_code
    ON salary_profile (code)
    WHERE code IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_salary_profile_scope_user
    ON salary_profile (scope, user_id);

CREATE TABLE IF NOT EXISTS salary_profile_schedule (
    id UUID PRIMARY KEY REFERENCES salary_profile(id) ON DELETE CASCADE,
    source_note TEXT
);

CREATE TABLE IF NOT EXISTS salary_profile_point (
    id UUID PRIMARY KEY DEFAULT uuidv7(),
    profile_id UUID NOT NULL REFERENCES salary_profile_schedule(id) ON DELETE CASCADE,
    effective_date DATE NOT NULL,
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY')),
    note TEXT,
    CONSTRAINT uq_salary_profile_point_profile_date UNIQUE (profile_id, effective_date)
);

CREATE INDEX IF NOT EXISTS idx_salary_profile_point_profile_date
    ON salary_profile_point (profile_id, effective_date);

CREATE TABLE IF NOT EXISTS salary_profile_formula (
    id UUID PRIMARY KEY REFERENCES salary_profile(id) ON DELETE CASCADE,
    start_year INTEGER NOT NULL CHECK (start_year >= 1900 AND start_year <= 2200),
    starting_amount NUMERIC(12, 2) NOT NULL CHECK (starting_amount > 0),
    salary_period TEXT NOT NULL CHECK (salary_period IN ('ANNUAL', 'MONTHLY')),
    annual_increase_pct NUMERIC(6, 2) NOT NULL CHECK (annual_increase_pct >= 0 AND annual_increase_pct <= 500)
);

COMMIT;
