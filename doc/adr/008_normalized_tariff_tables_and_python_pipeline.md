# ADR 008: Normalized Tariff Matrix Schema (`tariff_table` / `tariff_entry` / `tariff_step`) & Python Extraction Pipeline

## Status
Accepted

## Context
Comparing user salary histories against real German collective agreements and civil service pay scales required representing heterogeneous sparse 2D pay matrices:
- **TVöD Bund 2026** (web table, groups `E 1`–`E 15Ü`, numeric steps `1`–`6`, sparse on `E 1` and `E 15Ü`)
- **IG Metall ERA Bayern** (`EG-IGM.pdf`, groups `EG 1`–`EG 12`, alphabetic steps `A`/`B`/`C`, sparse across groups)
- **Besoldungsordnung A Bayern** (`EG-A-Bayern.pdf`, groups `A 3`–`A 16`, numeric steps `2`–`11`, sparse leading/trailing steps)

Flattening every `(table, pay_group, step)` combination into a single dropdown or flat `salary_profile` list produces hundreds of unwieldy entries and loses the natural 3-level hierarchy.

## Decision
1. **Two-Stage Python Pipeline (`eg-gen.py` → `convert.py`)**:
   - `eg-gen.py` takes a profile (`TVÖD`, `IGM`, `A`), crawls/parses the upstream HTML or PDF layout, and emits a single **canonical JSON** matrix with string `step` keys, exact 2-decimal monthly EUR amounts, and first-class sparsity.
   - `convert.py` converts one or more canonical JSON files into two normalized UTF-8 seed CSVs (`src/main/resources/data/tariff-tables.csv` and `src/main/resources/data/tariff-steps.csv`).
2. **Normalized 3-Table PostgreSQL 18 Schema**:
   - `tariff_table` → `tariff_entry` (`pay_group`, `sort_order`) → `tariff_step` (`step TEXT`, `sort_order`, `effective_date DATE`, `valid_until DATE`, `amount NUMERIC(12,2)`), all using native `UUIDv7` PKs, `TEXT`, `DATE`, and `TIMESTAMPTZ`.
   - Storing `effective_date` on `tariff_step` allows appending future or historical tariff rounds for the same `(table, pay_group, step)` without schema changes.
   - `TariffDataSeeder` idempotently upserts both CSVs on startup (`@Order(25)`).
3. **Cascading Bootstrap v6 Alpha Menus on `/compare`**:
   - Exposed the normalized catalog as an inert `<script type="application/json" id="vpimon-tariff-catalog">` payload paired with CSP-safe `/js/vpimon-tariff-menu.js` (zero `<select>` tags).
   - Selecting a **Tariff Table** dynamically updates the **Pay Group (`tariff_entry`)** menu, and selecting a **Pay Group** dynamically updates the **Step (`tariff_step`)** menu to show only valid steps and their monthly amounts.

## Consequences & Trade-offs
- **Benefits**: Clean 3-level UX for 246+ tariff cells, exact representation of both numeric and alphabetic sparse steps, reproducible CSV regeneration from authoritative PDFs/URLs, and seamless future multi-year tariff expansion.
- **Trade-offs**: PDF layout parsing depends on `pdftotext -layout` (Poppler) and column alignment in upstream PDFs; automated `unittest` tests (`tests/test_eg_gen.py`) guard against upstream formatting regressions.
