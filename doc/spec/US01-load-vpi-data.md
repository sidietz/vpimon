# US01: Load and Persist Historical VPI Data

**Status:** Draft — Pending User Refinement  
**Priority:** High (Foundational)

## User Story
As the **vpimon system**, I want to parse and persist historical German Consumer Price Index (Verbraucherpreisindex, VPI) data from `vpi.csv` into PostgreSQL so that inflation calculations can be performed reliably and efficiently against authoritative Destatis figures.

## Context
- Data source: [`vpi.csv`](../../vpi.csv), derived from Destatis table `61111-0002` (*Verbraucherpreisindex für Deutschland*, base year `2020 = 100`).
- Columns in `vpi.csv`: `year,month,vpi,bym`
  - `year`: 4-digit calendar year (`1991`–`2026`).
  - `month`: German month name (`Januar`, `Februar`, `März`, `April`, `Mai`, `Juni`, `Juli`, `August`, `September`, `Oktober`, `November`, `Dezember`).
  - `vpi`: Consumer Price Index (`2020 = 100`), formatted with a German decimal comma (e.g., `"60,5"`), or `...` when not yet published (e.g., `2026,Dezember,...,...`).
  - `bym`: Month-over-month percentage change (*Veränderung zum Vormonat*), formatted with a German decimal comma (e.g., `"0,5"`, `"-0,1"`), or special Destatis symbols: `.` (not available), `-` (zero / no change), `...` (not yet published).

## Acceptance Criteria
1. **Schema & Entity**:
   - A `vpi_entry` table exists in PostgreSQL with a native `UUID` primary key (`DEFAULT uuidv7()`), `year` (`INTEGER`), `month` (`SMALLINT`, 1–12), `vpi_value` (`NUMERIC(8,2)` nullable for unpublished months, or omitted), `mom_change_pct` (`NUMERIC(6,2)` nullable), and `updated_at` (`TIMESTAMPTZ`).
   - A unique constraint enforces `(year, month)` uniqueness.
2. **CSV Parsing**:
   - German month names map accurately to `java.time.Month` (1–12), including UTF-8 umlauts (`März`).
   - German decimal commas (`"60,5"`, `"-0,1"`) are parsed into exact `BigDecimal` values.
   - Destatis markers are handled cleanly:
     - `...` → skipped or stored as `null` (not treated as an error).
     - `.` → `null` for `mom_change_pct`.
     - `-` → `0.0` (or `null`, to be confirmed) for `mom_change_pct`.
3. **Idempotent Startup Import**:
   - On application startup, `vpimon` loads `vpi.csv` from a configurable path/classpath resource.
   - Re-running the import with the same or updated CSV upserts records by `(year, month)` without creating duplicates.
4. **Annual Aggregation**:
   - The system can compute the annual average VPI for any year with at least one published month, and reports how many months (`monthCount`, 1–12) contributed to that average so incomplete years (e.g., 2026 with 11 months) are clearly identified.
5. **Verification**:
   - Integration tests (`*IT.java` using Testcontainers PostgreSQL) verify full import of `vpi.csv`, idempotency on re-import, and accurate handling of special markers.

## Open Questions for Refinement
- Should rows where `vpi` is `...` (unpublished, e.g., Dec 2026) be skipped during import or stored with `vpi_value = NULL`?
- Should `-` in `bym` be stored as `0.00` (exact Destatis meaning: zero change) or `NULL`?
- Should `vpi.csv` be bundled inside `src/main/resources/data/vpi.csv` as the default seed file, with an optional external file path override via `@ConfigurationProperties`?
