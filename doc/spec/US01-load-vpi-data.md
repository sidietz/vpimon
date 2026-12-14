# US01: Load and Persist Historical VPI Data

**Status:** Refined — Ready for Implementation  
**Priority:** High (Foundational)

## User Story
As a **website owner**, I want to parse and persist historical Consumer Price Index (Verbraucherpreisindex, VPI) data from `vpi.csv` into PostgreSQL—tagged with an ISO 3166-1 alpha-2 country code—so that inflation calculations can be performed reliably against authoritative figures today (Germany, `DE`) and extended to additional countries later without schema rewrites.

## Context
- Initial data source: [`vpi.csv`](../../vpi.csv), derived from Destatis table `61111-0002` (*Verbraucherpreisindex für Deutschland*, base year `2020 = 100`, country code `DE`).
- `vpi.csv` will be bundled in the application classpath at `src/main/resources/data/vpi.csv` as the default seed dataset (with an optional external file path override via `@ConfigurationProperties`). In [`US05`](US05-browse-and-update-vpi-data.md), administrators will be able to upload updated CSVs in the same format.
- Columns in `vpi.csv`: `year,month,vpi,bym`
  - `year`: 4-digit calendar year (`1991`–`2026`).
  - `month`: German month name (`Januar`, `Februar`, `März`, `April`, `Mai`, `Juni`, `Juli`, `August`, `September`, `Oktober`, `November`, `Dezember`).
  - `vpi`: Consumer Price Index (`2020 = 100`), formatted with a German decimal comma (e.g., `"60,5"`), or `...` when not yet published (e.g., `2026,Dezember,...,...`).
  - `bym`: Month-over-month percentage change (*Veränderung zum Vormonat*), formatted with a German decimal comma (e.g., `"0,5"`, `"-0,1"`), or special Destatis symbols: `.` (not available), `-` (zero / no change), `...` (not yet published).

## Acceptance Criteria
1. **Schema & Entity (Multi-Country Ready)**:
   - A `vpi_entry` table exists in PostgreSQL with:
     - `id`: `UUID PRIMARY KEY DEFAULT uuidv7()`
     - `country_code`: `TEXT NOT NULL` — ISO 3166-1 alpha-2 uppercase country code (e.g., `DE`), enforced with `CHECK (country_code ~ '^[A-Z]{2}$')` (using `TEXT` per [`AGENTS.md`](../../AGENTS.md)).
     - `year`: `INTEGER NOT NULL`
     - `month`: `SMALLINT NOT NULL CHECK (month BETWEEN 1 AND 12)`
     - `vpi_value`: `NUMERIC(8,2)` (nullable — `NULL` for unpublished placeholder months such as `2026-12`)
     - `mom_change_pct`: `NUMERIC(6,2)` (nullable — `NULL` for unavailable/unpublished months)
     - `updated_at`: `TIMESTAMPTZ NOT NULL`
   - A unique constraint enforces `(country_code, year, month)` uniqueness.
2. **CSV Parsing**:
   - Bundled `src/main/resources/data/vpi.csv` is imported under country code `DE`.
   - German month names map accurately to `java.time.Month` (1–12), including UTF-8 umlauts (`März`).
   - German decimal commas (`"60,5"`, `"-0,1"`) are parsed into exact `BigDecimal` values.
   - Destatis markers are parsed deterministically:
     - `...` (not yet published, e.g., `2026,Dezember,...,...`) → persist row with `vpi_value = NULL` and `mom_change_pct = NULL`.
     - `.` (not available, e.g., `1991,Januar` `bym`) → `mom_change_pct = NULL`.
     - `-` (exact zero / no change) → `mom_change_pct = 0.0`.
3. **Idempotent Startup Import**:
   - On application startup, `vpimon` loads the bundled `vpi.csv` (or configured override path).
   - Re-running the import with the same or updated CSV upserts records by `(country_code, year, month)` without creating duplicates.
4. **Annual Aggregation**:
   - The system computes the annual average VPI per `(country_code, year)` across all published months (`vpi_value IS NOT NULL`), and reports `monthCount` (1–12) so incomplete years (e.g., 2026 with 11 published months) are clearly identified.
5. **Verification**:
   - Integration tests (`*IT.java` using Testcontainers PostgreSQL) verify full import of `vpi.csv` for `DE`, `(country_code, year, month)` uniqueness, idempotency on re-import, and accurate handling of special markers.

## Design Trade-Off: `NULL` vs. `0.0` (vs. Skipping) for Missing Values

### 1. Unpublished `vpi_value` (e.g., `2026,Dezember,...,...`)

| Approach | Pros | Cons |
|---|---|---|
| **`NULL`** *(Recommended if keeping placeholder rows)* | - Semantically accurate: distinguishes "not yet published" from an actual index value.<br>- PostgreSQL `AVG(vpi_value)` and `COUNT(vpi_value)` automatically ignore `NULL`s, so 2026's average is still computed correctly over Jan–Nov (11 months).<br>- Preserves the full 12-month calendar grid in the VPI explorer UI (can display `"n/a"` or `"pending"` for Dec 2026). | - Requires null checks in Java (`VpiEntry.getVpiValue()`) and `WHERE vpi_value IS NOT NULL` when querying the latest published month.<br>- Slightly more defensive code in calculations. |
| **`0.0`** *(Strongly discouraged)* | - Non-null column (`NOT NULL`), avoiding null checks in Java. | - **Corrupts aggregations**: `AVG(vpi_value)` for 2026 would include `0.0`, dropping the average from `124.9` to `114.5` (~8.3% error).<br>- **Division-by-zero risk**: $\text{salary} \times \frac{\text{VPI}_{\text{target}}}{\text{VPI}_{\text{base}}}$ throws `ArithmeticException` if `0.0` is used as a base, or produces `0.00 EUR` if used as a target.<br>- Misleading in UI/charts (causes a cliff drop to 0). |
| **Skip row on import** *(Alternative to `NULL`)* | - `vpi_value` can remain `NOT NULL` in PostgreSQL.<br>- Every row in `vpi_entry` is guaranteed to be a valid, published index point.<br>- Simpler queries (`ORDER BY year DESC, month DESC LIMIT 1` always returns the latest published month). | - Loses visibility that Dec 2026 was present in the CSV as pending (`...`).<br>- Must ensure UI still clearly indicates "11/12 months published" via `COUNT(*)`. |

### 2. Month-over-Month Change `mom_change_pct` (`bym`)

In `vpi.csv`, there are two distinct cases for non-numeric `bym`:
- **`.` (1991 Januar) and `...` (2026 Dezember)** → truly missing / not available.
  - **`NULL` *(Recommended)***: accurately represents "unknown / not available" and avoids skewing average MoM statistics.
  - **`0.0`**: falsely claims 0% inflation occurred in that month.
- **`-` (e.g., 1991 März, where VPI stayed `60,8` → `60,8`)** → Destatis's official symbol for **exact zero** (no change).
  - **`0.0` *(Recommended)***: mathematically true (`60.8 -> 60.8` is `0.0%` change), renders cleanly in charts/tables, and keeps MoM averages accurate.
  - **`NULL`**: loses real data points (flat months would be omitted from MoM averages and cause gaps in charts).

## Resolved Decisions
1. **Unpublished `vpi` rows (`...`, e.g., Dec 2026)**: Persist the placeholder row with `vpi_value = NULL` and `mom_change_pct = NULL`. Queries for latest published data and annual averages filter on `vpi_value IS NOT NULL`.
2. **`bym` (`mom_change_pct`) mapping**: `.` and `...` → `NULL`; `-` → `0.0`.
3. **Multi-country schema**: Include `country_code` (ISO 3166-1 alpha-2, `TEXT NOT NULL`, defaulting to `DE` for the bundled dataset) in the `(country_code, year, month)` unique constraint.
4. **Seed data**: Bundle `vpi.csv` in `src/main/resources/data/vpi.csv` with optional external override via `@ConfigurationProperties`; admin CSV upload is handled in [`US05`](US05-browse-and-update-vpi-data.md).

