# Architectural Decisions

This document indexes the Architectural Decision Records (ADRs) for `vpimon`.

| ADR | Title | Status |
|---|---|---|
| [ADR 001](doc/adr/001_vpi_data_model_and_ingestion.md) | Multi-Country VPI Data Model, Missing-Value Semantics, and Ingestion | Accepted |
| [ADR 002](doc/adr/002_authentication_and_security.md) | PostgreSQL-Backed Authentication, Argon2 Hashing, and Fail-Closed RBAC | Accepted |
| [ADR 003](doc/adr/003_user_management_and_tokens.md) | Single-Use Hashed Tokens, Self-Registration, and Mailpit Local Testing | Accepted |
| [ADR 004](doc/adr/004_salary_history_and_d3_charts.md) | User-Scoped Salary History, CSV Portability, and CSP-Safe D3.js Charting | Accepted |
| [ADR 005](doc/adr/005_salary_profile_comparison.md) | Salary Profile Comparison, JOINED Profile Hierarchy, and Unified CSV Provisioning | Accepted |
| [ADR 006](doc/adr/006_readonly_rest_api_and_mcp_bearer_auth.md) | Read-Only Public REST API and Bearer-Authenticated Spring AI MCP Server | Accepted |
| [ADR 007](doc/adr/007_i18n_cookie_locale_and_strict_decimal_parsing.md) | Cookie-Persisted i18n (`de` Default) and Strict Locale-Matching Decimal Parsing | Accepted |
| [ADR 008](doc/adr/008_normalized_tariff_tables_and_python_pipeline.md) | Normalized Tariff Matrix Schema (`tariff_table` / `tariff_entry` / `tariff_step`) & Python Extraction Pipeline | Accepted |
