# ADR 005: Salary Profile Comparison, JOINED Profile Hierarchy, and Unified CSV Provisioning

## Status
Accepted

## Context
With personal salary history ([ADR 004](004_salary_history_and_d3_charts.md)) in place, authenticated users needed a way to benchmark their actual salary progression against two distinct kinds of reference profiles:
1. **`SYSTEM_WIDE`** tariff schedules shared across all users (e.g., German A10, TVöD E12, IG Metall EG8), where pay changes occur on discrete effective dates.
2. **`USER_DEFINED`** growth profiles owned by individual users, defined by an explicit start year, starting salary, and fixed yearly percentage increase (including fractional rates such as `2.5%`).

Both profile kinds also needed to model annual **additional compensation** (e.g., 13th month salary, *Jahressonderzahlung*, or fixed bonuses) and support portable CSV import/export — with the same CSV pipeline provisioning `SYSTEM_WIDE` reference data idempotently at startup.

## Decision
1. **Polymorphic `InheritanceType.JOINED` Persistence**:
   - Modeled `SalaryProfile` as an abstract JPA entity mapped to `salary_profile` (`@DiscriminatorColumn(name = "profile_kind", columnDefinition = "TEXT")`, native PostgreSQL 18 `UUIDv7` PK, `TEXT` columns, `TIMESTAMPTZ` audit timestamps) with concrete joined subclasses `ScheduleSalaryProfile` (`salary_profile_schedule` + child `salary_profile_point`) and `FormulaSalaryProfile` (`salary_profile_formula`).
   - Enforced scope/ownership integrity directly in PostgreSQL via `CHECK ((scope = 'SYSTEM_WIDE' AND user_id IS NULL) OR (scope = 'USER_DEFINED' AND user_id IS NOT NULL))` and `ON DELETE CASCADE` on `user_id`.
   - Placed `additional_compensation_type` (`NONE`, `FIXED_ANNUAL_EUR`, `PERCENT_OF_BASE`, `EXTRA_MONTHS`), `additional_compensation_value`, and `additional_compensation_label` on the root `salary_profile` table, defaulting to `EXTRA_MONTHS = 1.00` (`"13th month salary"`).
2. **Unified CSV Import/Export & Startup Provisioning**:
   - Implemented `SalaryProfileCsvService` with a single 16-column UTF-8 RFC-4180 CSV format covering both `SCHEDULE` and `FORMULA` profiles, standard `.` decimals, atomic `@Transactional` rollback on validation errors, and formula-injection neutralization on export.
   - `SalaryProfileSeeder` (`ApplicationRunner`, `@Order(20)`) calls `SalaryProfileCsvService.importSystemWideCsv(...)` on `classpath:data/salary-profiles.csv` (or an external override path via `SalaryProfileProperties`) to idempotently upsert `SYSTEM_WIDE` profiles by `profile_code`.
   - User CSV imports (`POST /compare/profiles/import`) always force `scope = USER_DEFINED`, bind `user_id` to the authenticated principal, and clear `code = null` so users can export a `SYSTEM_WIDE` profile as a template and re-import it as their own custom profile without colliding with the unique `code` index.
3. **Single-Profile Comparison UI & CSP-Safe D3.js Charting**:
   - Added a `Compare` (`/compare`) link strictly between `History` and `Account` for authenticated users in `templates/fragments/navbar.html`.
   - Built `templates/compare.html` using Bootstrap v6 Alpha Menus (zero `<select>` tags) and `<dialog class="dialog">` confirmations, paired with `/js/vpimon-compare-chart.js` (D3.js via WebJars and inert `<script type="application/json">` payload).

## Consequences & Trade-offs
- **Benefits**: Clean normalized schema without nullable cross-type columns, single source of truth for CSV import/export and system-wide seeding, strict DB-level and service-level ownership isolation, and exact `BigDecimal` arithmetic for fractional compound increases and additional compensation.
- **Trade-offs**: Updating `SYSTEM_WIDE` reference schedules requires updating the CSV resource (or configuring `vpimon.profiles.override-file`) and restarting; a dedicated `/admin/profiles` UI can be layered on top of `SalaryProfileCsvService` later if needed.
