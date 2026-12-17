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
