# ADR 001: Multi-Country VPI Data Model, Missing-Value Semantics, and Ingestion

### Status
Accepted

### Context
`vpimon` requires authoritative historical Consumer Price Index (VPI) data to calculate inflation-adjusted salaries. The initial dataset is Destatis table `61111-0002` for Germany (`2020 = 100`, 1991–2026, 432 monthly rows), which includes German month names, comma-formatted decimals, and Destatis sentinel symbols (`.` not available, `-` exact zero, `...` not yet published, such as `2026-12`). The application must also be extensible to additional countries in the future without breaking schema changes.

### Decision
1. **Multi-Country Schema & Native UUIDv7**:
   - Store monthly index points in `vpi_entry` with `id UUID PRIMARY KEY DEFAULT uuidv7()` (PostgreSQL 18 native `uuidv7()` + Hibernate `@UuidGenerator(style = VERSION_7)`), `country_code TEXT NOT NULL CHECK (country_code ~ '^[A-Z]{2}$')` (ISO 3166-1 alpha-2, defaulting to `DE`), and a unique constraint on `(country_code, year, month)`.
   - Use `TIMESTAMPTZ` mapped to `OffsetDateTime` with dynamic `ZoneId` via `TimeZoneConfig`.
2. **Baseline Schema & Validation**:
   - Maintain `src/main/resources/db/schema-init.sql` as the single authoritative baseline schema and set `spring.jpa.hibernate.ddl-auto=validate`.
3. **Missing-Value Semantics**:
   - Unpublished `vpi` placeholder rows (`...`, e.g., `2026-12`) are persisted with `vpi_value = NULL` and `mom_change_pct = NULL` rather than `0.0` (which would corrupt averages and risk division-by-zero).
   - Month-over-month change (`bym`) maps `.` and `...` to `NULL`, and `-` to `0.0` (Destatis's exact zero change).
   - All annual average and latest-published queries filter on `vpi_value IS NOT NULL`, computing exact `BigDecimal` averages from `SUM(vpiValue) / COUNT(vpiValue)` (`MathContext.DECIMAL64`) and exposing `monthCount` to identify incomplete years.
4. **Bundled Seed & Idempotent Upsert**:
   - Bundle `vpi.csv` at `src/main/resources/data/vpi.csv` with an optional external override path via `VpiProperties` (`vpimon.vpi.*`).
   - `VpiImportService` performs transactional idempotent upserts by `(country_code, year, month)`, preserving existing UUIDs and skipping unchanged rows.

### Consequences & Trade-offs
- **Benefits**: Future multi-country support requires no schema migration; `NULL` placeholders preserve full 12-month calendar visibility without skewing averages; startup seeding is safe to re-run and directly reusable by admin CSV upload in US07.
- **Trade-offs**: Queries for published index values must consistently guard with `vpi_value IS NOT NULL`; requires PostgreSQL 18+ for native `uuidv7()`.
