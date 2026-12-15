# ADR 004: User-Scoped Salary History, CSV Portability, and CSP-Safe D3.js Charting

### Status
Accepted

### Context
`US06` enables authenticated users to persist multi-year salary milestones, compare nominal raises against German VPI purchasing power, import/export their history as CSV, and inspect visual progression charts. The solution must enforce strict per-user isolation, preserve `AGENTS.md` §5 (`LocalDate` for pure dates, `OffsetDateTime` for audit timestamps), and remain compatible with the strict `'self'` `Content-Security-Policy` established in ADR 002.

### Decision
1. **User-Scoped `salary_entry` Schema**:
   - Store milestones in `salary_entry` (`UUID PRIMARY KEY DEFAULT uuidv7()`, `user_id UUID REFERENCES app_user(id) ON DELETE CASCADE`, `effective_date DATE`, `amount NUMERIC(12,2)`, `salary_period TEXT`, `label TEXT`, `TIMESTAMPTZ` audit columns).
   - Scope all reads/writes/deletes by `(id, user_id)` in `SalaryEntryRepository` so cross-user access is impossible.
   - Ship `migration_2026-12-15_3.sql` (`BEGIN; ... COMMIT;`) alongside updated `schema-init.sql`.
2. **Baseline Progression Model**:
   - Normalize all salary entries to annual EUR via `SalaryPeriod.toAnnual(...)` and anchor the purchasing-power baseline to the user's earliest saved salary entry and its year's annual average VPI.
   - Compute year-by-year active nominal salary, required baseline salary, YoY inflation %, and real surplus/shortfall through the latest published VPI year (including partial-year notices for incomplete years such as `2026`).
3. **CSP-Safe D3.js Charting via WebJars**:
   - Bundle `org.webjars.npm:d3:7.9.2` via WebJars (`/webjars/d3/dist/d3.min.js`) rather than an external CDN.
   - Pass numeric chart series to `/js/vpimon-history-chart.js` inside an inert `<script type="application/json">` element so no inline executable JS is needed under strict `'self'` CSP.
4. **Safe CSV Export & Atomic Import**:
   - Export `effective_date,amount,salary_period,label` in UTF-8 with RFC-4180 quoting and formula-injection neutralization (prefixing leading `=`, `+`, `-`, `@`, `\t`, `\r` with `'`).
   - Bound multipart uploads (`1MB`) and wrap CSV import in a single `@Transactional` boundary so any malformed row rolls back cleanly without partial writes.

### Consequences & Trade-offs
- **Benefits**: Zero external CDN dependencies, strict CSP preserved, GDPR-friendly cascade deletion on account removal, and atomic CSV portability.
- **Trade-offs**: Annual progression currently uses each entry's calendar year annual average VPI (consistent with the calculator's annual default); sub-year intra-year pro-rating can be added later if needed.
