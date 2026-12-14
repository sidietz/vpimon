# US05: Browse Historical VPI Data and Upload Updated CSV

**Status:** Draft — Pending User Refinement  
**Priority:** Medium

## User Story
As a **user or administrator**, I want to browse the loaded German VPI dataset in the web interface and upload newly published Destatis CSV files so that I can verify the underlying index figures and keep `vpimon` up to date without redeploying.

## Context
Destatis publishes monthly updates to table `61111-0002` (both the raw Destatis export `61111-0002_de.csv` and the cleaned `vpi.csv` produced in [`stage1.ipynb`](../../stage1.ipynb)). Users need transparency into the exact index numbers used, and maintainers need an easy way to ingest new months.

## Acceptance Criteria
1. **VPI Data Explorer**:
   - Dedicated Web UI view showing the historical VPI dataset, with:
     - Summary metadata: base year (`2020 = 100`), earliest/latest published month, total records loaded.
     - Year filter using a Bootstrap v6 Menu (all years or a specific year).
     - Annual overview table (Year, Annual Avg VPI, YoY Inflation %, Months Published) and expandable/filtered monthly detail (Year, Month, VPI, MoM Change %).
2. **CSV Upload & Refresh**:
   - Authenticated admin/user can upload a new `vpi.csv` file (with target ISO 3166-1 alpha-2 `country_code`, defaulting to `DE`) via a CSRF-protected form (or `<dialog class="dialog">`).
   - Validates file format, size limit, and column structure before applying changes.
   - Executes an atomic transactional upsert by `(country_code, year, month)`: reports how many rows were inserted, updated, or skipped (e.g., unpublished `...` rows).
   - Rejects malformed CSVs with a generic user-friendly error message while logging technical details server-side.
3. **Optional Raw Destatis Support**:
   - Optionally auto-detect and parse raw semicolon-delimited Destatis `61111-0002_de.csv` directly (removing the need for the manual Python notebook step).

## Open Questions for Refinement
- Should `vpimon` support uploading **raw Destatis `61111-0002_de.csv`** directly in addition to `vpi.csv`?
- Should VPI CSV upload be restricted to an `ADMIN` role, or available to any authenticated user (or CLI/startup only)?
