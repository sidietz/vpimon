# Implementation Plan — Unified Tariff Pipeline (`eg-gen.py`, `convert.py`), Normalized `tariff_step` Schema & Cascading Compare UI

**Date:** 2026-12-17  
**Status:** Implemented (v0.0.1)

## Goal
Build an end-to-end tariff data pipeline and normalized database + UI architecture supporting **TVöD Bund 2026**, **IG Metall ERA Bayern** (`A`/`B`/`C` steps), and **Besoldungsordnung A Bayern** (`2`–`11` steps):
1. **`eg-gen.py`**: Crawls/parses each source (`TVÖD`, `IGM`, `A`) into a single **canonical JSON** matrix format (monthly EUR salaries).
2. **`convert.py`**: Converts one or more canonical JSON files into **two normalized CSV files** (`tariff-tables.csv` and `tariff-steps.csv`) ready for `vpimon` startup seeding.
3. **Normalized PostgreSQL 18 Schema & JPA Model**: Introduces `tariff_table` → `tariff_entry` (e.g., `EG 1`, `E 12`, `A 10`) → `tariff_step` (e.g., `A`/`B`/`C`, `1`–`6`, `2`–`11` with `effective_date` and `amount`), seeded idempotently on startup.
4. **Cascading Bootstrap v6 Alpha Menus on `/compare`**: Users select **Tariff Table** (`IG Metall`, `TVöD`, `A`) → **Pay Group (`tariff_entry`)** → **Step (`tariff_step`)** using three dynamically updating Bootstrap v6 **Menus** (zero `<select>` tags, strict `'self'` CSP, full German & English i18n per `AGENTS.md` §9.6).

---

## Proposed Changes

### 1. Python Data Extraction & Conversion Pipeline
- **[NEW] `eg-gen.py`** (executable Python 3 CLI at repo root):
  - Positional `profile`: `TVÖD` (`TVOED`), `IGM`, `A`.
  - Options: `--output / -o` (default `stdout`), `--url` (default `https://oeffentlicher-dienst.info/c/t/rechner/tvoed/bund?id=tvoed-bund-2026&matrix=1`), `--pdf` (default `EG-IGM.pdf` / `EG-A-Bayern.pdf`).
  - Emits canonical JSON (`schema_version: 1`, `profile`, `table_code`, `name`, `country_code`, `region`, `currency: "EUR"`, `salary_period: "MONTHLY"`, `effective_date`, `valid_until`, `source`, `steps`, `groups: [{pay_group, sort_order, steps: {<step>: "<amount>"}}]`).
  - Parsers:
    - `TVÖD`: `requests` (`iso-8859-15`) + `BeautifulSoup` (`lxml`), parses `Gültigkeit der Tabelle: 01.05.2026 - 31.03.2027`, normalizes `\xa0` in `E 1`–`E 15Ü`, maps steps `1`–`6`.
    - `IGM`: `pdftotext -layout EG-IGM.pdf` page 1, isolates `Bayern` columns (`Stufe A`, `Stufe B`, `Stufe C`), parses `gültig ab 01.04.2026`, extracts `EG 1`–`EG 12`, skips `-`.
    - `A`: `pdftotext -layout EG-A-Bayern.pdf`, parses `Gültig ab 1. Oktober 2026`, maps amounts by column alignment to steps `2`–`11`, normalizes `A 3`–`A 16`.
- **[NEW] `convert.py`** (executable Python 3 CLI at repo root):
  - Accepts one or more canonical JSON input files (`convert.py tvoed.json igm.json a.json --out-dir src/main/resources/data`).
  - Emits two normalized UTF-8 CSV files:
    1. **`tariff-tables.csv`**: `table_code,profile,name,region,country_code,currency,salary_period,additional_compensation_type,additional_compensation_value,additional_compensation_label,source`
    2. **`tariff-steps.csv`**: `table_code,pay_group,group_sort_order,step,step_sort_order,effective_date,valid_until,amount`
  - Supports `--additional-months` (default `1.00`, label `"13th month salary"`).
- **[NEW] Generated Seed CSVs**:
  - Run `eg-gen.py` + `convert.py` to generate [`src/main/resources/data/tariff-tables.csv`](../../src/main/resources/data/tariff-tables.csv) and [`src/main/resources/data/tariff-steps.csv`](../../src/main/resources/data/tariff-steps.csv) containing the real 2026 `TVÖD` Bund, `IGM` Bayern, and `A` Bayern data.
- **[NEW] `tests/test_eg_gen.py`**:
  - Python `unittest` suite verifying `eg-gen.py` (all 3 parsers) and `convert.py` (2-CSV output schema, exact values, sparsity, sort order).

---

### 2. Normalized PostgreSQL 18 Schema & Migration (`AGENTS.md` §4–7)
- **[MODIFY] [`src/main/resources/db/schema-init.sql`](../../src/main/resources/db/schema-init.sql)**
  - Add three normalized tables (`UUIDv7` PKs, `TEXT`, `DATE`, `TIMESTAMPTZ`):
    - `tariff_table`: `id`, `table_code TEXT NOT NULL UNIQUE`, `profile TEXT NOT NULL`, `name TEXT NOT NULL`, `region TEXT NOT NULL`, `country_code TEXT NOT NULL DEFAULT 'DE'`, `currency TEXT NOT NULL DEFAULT 'EUR'`, `salary_period TEXT NOT NULL DEFAULT 'MONTHLY'`, `additional_compensation_type TEXT NOT NULL DEFAULT 'EXTRA_MONTHS'`, `additional_compensation_value NUMERIC(12,2) NOT NULL DEFAULT 1.00`, `additional_compensation_label TEXT`, `source TEXT`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`.
    - `tariff_entry`: `id`, `table_id UUID NOT NULL REFERENCES tariff_table(id) ON DELETE CASCADE`, `pay_group TEXT NOT NULL`, `sort_order INTEGER NOT NULL`, `UNIQUE (table_id, pay_group)`.
    - `tariff_step`: `id`, `entry_id UUID NOT NULL REFERENCES tariff_entry(id) ON DELETE CASCADE`, `step TEXT NOT NULL`, `sort_order INTEGER NOT NULL`, `effective_date DATE NOT NULL`, `valid_until DATE`, `amount NUMERIC(12,2) NOT NULL CHECK (amount > 0)`, `UNIQUE (entry_id, step, effective_date)`.
- **[NEW] `src/main/resources/db/migrations/migration_2026-12-17_1.sql`**
  - Transactional (`BEGIN; ... COMMIT;`) incremental migration creating `tariff_table`, `tariff_entry`, `tariff_step`, and indexes for existing databases.

---

### 3. JPA Entities, Seeding & Comparison Integration (`de.oberamsystems.vpimon.tariff` & `comparison`)
- **[NEW] Entities (mutable JavaBeans with Lombok, `AGENTS.md` §6)**:
  - `TariffTable`, `TariffEntry`, `TariffStep`
- **[NEW] Repositories**:
  - `TariffTableRepository`, `TariffEntryRepository`, `TariffStepRepository`
- **[NEW] `TariffProperties`** (`@ConfigurationProperties(prefix = "vpimon.tariffs")`) & **`TariffDataSeeder`** (`ApplicationRunner`, `@Order(25)`):
  - Idempotently upserts `tariff-tables.csv` and `tariff-steps.csv` on startup (`spring.jpa.hibernate.ddl-auto=validate` compliant).
- **[MODIFY] [`SalaryComparisonService.java`](../../src/main/java/de/oberamsystems/vpimon/comparison/SalaryComparisonService.java)** & **[`SalaryComparisonReport.java`](../../src/main/java/de/oberamsystems/vpimon/comparison/SalaryComparisonReport.java)**:
  - Support comparing user's salary history against either:
    - A selected normalized **Tariff Step** (`tariffTableId`, `tariffEntryId`, `tariffStep`), evaluating the active `TariffStep` rows by `effective_date` + `TariffTable`'s additional compensation, OR
    - A `USER_DEFINED` custom profile (`profileId`, preserving all existing custom profile CRUD & CSV import/export).
  - Expose structured `tariffCatalog` (Tables → Entries → Steps) for the cascading UI menus.

---

### 4. Cascading Bootstrap v6 Alpha Menus & i18n (`/compare`)
- **[MODIFY] [`ComparisonController.java`](../../src/main/java/de/oberamsystems/vpimon/web/ComparisonController.java)**:
  - Accept optional `tariffTableId`, `tariffEntryId`, `tariffStep` query params alongside `profileId`.
  - Serialize `tariffCatalogJson` into an inert `<script type="application/json" id="vpimon-tariff-catalog">` element (100% CSP-safe).
- **[NEW] `src/main/resources/static/js/vpimon-tariff-menu.js`**:
  - Listens for selections on the **Tariff Table** Bootstrap v6 Menu, dynamically rebuilds the **Pay Group (`tariff_entry`)** `.menu` items, and when a Pay Group is selected, dynamically rebuilds the **Step (`tariff_step`)** `.menu` items (only valid steps for that group — e.g., `A` only for `EG 1`, `A`/`B`/`C` for `EG 4`, `6`–`11` for `A 15`).
  - Synchronizes hidden inputs (`tariffTableId`, `tariffEntryId`, `tariffStep`) cleanly without `<select>` elements or inline JS.
- **[MODIFY] [`src/main/resources/templates/compare.html`](../../src/main/resources/templates/compare.html)**:
  - Add the 3-step cascading Bootstrap v6 Menu selector card (**Tariff Table** → **Pay Group** → **Step** + **Compare** submit button) alongside the existing **My Custom Profiles** menu and CRUD/CSV workflows.
- **[MODIFY] [`messages_de.properties`](../../src/main/resources/messages_de.properties) & [`messages.properties`](../../src/main/resources/messages.properties)** (`AGENTS.md` §9.6):
  - Add matching German & English keys for the cascading tariff selector labels, placeholders, and badges with exact key parity.

---

### 5. Testing & Living Documentation
- **[NEW] `src/test/java/de/oberamsystems/vpimon/tariff/TariffComparisonIT.java`** (extending `AbstractIntegrationTest`):
  - Verifies startup seeding of all 3 normalized tariff tables (`DE_TVOED_BUND`, `DE_IGM_BAYERN`, `DE_A_BAYERN`), entry counts, sparse step counts, idempotent re-seeding, and exact monthly-to-annual + additional compensation comparison math.
- **[MODIFY] [`ComparisonWebIT.java`](../../src/test/java/de/oberamsystems/vpimon/web/ComparisonWebIT.java)**:
  - Verifies `/compare` renders the cascading Bootstrap v6 Menus (`vpimon-tariff-catalog`, zero `<select>`), and `GET /compare?tariffTableId=...&tariffEntryId=...&tariffStep=...` renders comparison results.
- **Living Documentation (`AGENTS.md` §1–3)**:
  - Update [`CHANGELOG.md`](../../CHANGELOG.md), create `doc/adr/008_normalized_tariff_tables_and_python_pipeline.md`, update [`DECISIONS.md`](../../DECISIONS.md), and mark plan `013` as **Implemented**.

---

## Verification Plan
- Run `python3 -m unittest discover -s tests -v` to verify `eg-gen.py` and `convert.py`.
- Run `./gradlew test` to verify all Java unit and PostgreSQL 18 Testcontainers integration tests pass (including `I18nWebIT` key parity).
