# AGENTS.md — Guidelines for AI Coding Agents in Java / Spring Boot Projects

This template establishes operational rules, architectural constraints, and repository maintenance protocols for AI agents working in modern Java / Spring Boot / PostgreSQL applications.

---

## 1. Core Principles & Philosophy

1. **Maintain Living Documentation & Plans**:
   - Every change altering schema, API, interfaces, or domain behavior must be documented immediately in [`CHANGELOG.md`](CHANGELOG.md).
   - Non-trivial technical, database, or architectural decisions must be formalized in [`DECISIONS.md`](DECISIONS.md).
   - All implementation plans must be saved additionally in the project's [`doc/plan/`](doc/plan/) directory.
2. **Never Break Working Invariants**:
   - Preserve database integrity, polymorphic hierarchies, security boundaries, and deterministic sorting rules.
3. **Verify with Live Tests & Health Checks**:
   - Always run the relevant test suite and verify build health before concluding tasks.

---

## 2. Maintaining [`CHANGELOG.md`](CHANGELOG.md)

- **Standard**: Follow [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
- **Location**: Update under the currently active version header (e.g. `## [X.Y.Z] - YYYY-MM-DD`).
- **Strict Category Order**: When adding sections under a version header, **always preserve this exact order**:
  1. `### Added` — for new features, entities, endpoints, or tests.
  2. `### Changed` — for changes in existing functionality, models, dependencies, or metrics.
  3. `### Deprecated` — for soon-to-be-removed features.
  4. `### Removed` — for now removed features.
  5. `### Fixed` — for any bug fix.
  6. `### Security` — for vulnerability remediations or security enhancements.
- **Format**: Concise, informative bullet points highlighting what changed and why.

---

## 3. Maintaining [`DECISIONS.md`](DECISIONS.md) & Implementation Plans ([`doc/plan/`](doc/plan/))

- **Standard**: Every major architectural, security, database, or infrastructural decision must be captured as an Architectural Decision Record (ADR).
- **Structure for New ADRs (saved in doc/adr/, e.g. doc/adr/001_initial_adr.md and linked from DECISIONS.md)**:
  ```markdown
  ## ADR 0XX: [Concise Decision Title]

  ### Status
  Accepted | Proposed | Superseded

  ### Context
  [Explain the problem, current limitations, bugs, or domain requirements.]

  ### Decision
  [Explain the chosen technical approach, schemas, diagrams, or code patterns.]

  ### Consequences & Trade-offs
  [Detail the benefits, constraints, and operational implications.]
  ```
- **Mandatory Mirroring in [`doc/plan/`](doc/plan/)**:
  - Whenever generating or updating an implementation plan (via `/plan` or planning workflows), AI agents must always save an identical copy in the workspace [`doc/plan/`](doc/plan/) folder (e.g. `doc/plan/001_initial_plan.md`, `doc/plan/003_sprint3_plan.md`).
  - This ensures all planned architecture, task breakdowns, and phase milestones remain transparent, tracked, and version-controlled within the repository.
- **Sync with `DECISIONS.md`**:
  - Implementation plans live in `doc/plan/`. Once implemented, summarize the core architectural decisions into an ADR in [`DECISIONS.md`](DECISIONS.md).

---

## 4. Identifiers & Primary Keys (Native UUIDv7)

- **Use Native UUIDv7 for Entity Primary Keys**:
  - UUIDv7 combines Unix epoch millisecond timestamps with cryptographically strong random bits.
  - **Why**: Provides time-ordered locality in B-Tree indices, completely eliminating index fragmentation, random I/O thrashing, and page splits under heavy insert loads, while preserving client-side or distributed ID generation.
- **Hibernate / JPA Mapping**:
  ```java
  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  @Column(name = "id", updatable = false, nullable = false)
  private UUID id;
  ```
- **PostgreSQL DDL & Data Types**:
  - Define primary keys as `id UUID PRIMARY KEY DEFAULT uuidv7()` where reasonable.
  - Always use `TEXT` instead of `VARCHAR` across all textual columns (the sole exception is PostgreSQL `ltree` path data type). In JPA entities, annotate with `@Column(columnDefinition = "TEXT")`.

---

## 5. Temporal Architecture & Timezones (`OffsetDateTime` & `TIMESTAMPTZ`)

1. **Universal `OffsetDateTime` for Timestamps**:
   - Never use `LocalDateTime` for points in time or physical events. `LocalDateTime` lacks timezone context, leading to ambiguous daylight saving time (DST) calculations and JDBC driver mapping errors (e.g. unexpected `Instant` casting exceptions).
   - **PostgreSQL Column Type**: `TIMESTAMPTZ` (`TIMESTAMP WITH TIME ZONE`).
   - **Java Model Type**: `java.time.OffsetDateTime`.
2. **Pure Dates Remain `LocalDate`**:
   - Dates without a time component (e.g. birthdays, start dates, purchase dates) must strictly remain `java.time.LocalDate` mapped to SQL `DATE`.
3. **No Hardcoded Timezone Literals**:
   - Never write hardcoded timezone literals (e.g. `"Europe/Berlin"`, `"UTC"`) in application business logic.
   - Always resolve timezones dynamically from configuration (e.g. `TimeZoneConfig.getZoneId()` bound to `spring.jpa.properties.hibernate.jdbc.time_zone`).
4. **HTML5 `<input type="datetime-local">` Spring MVC Binding**:
   - HTML5 datetime-local inputs send strings in `yyyy-MM-dd'T'HH:mm` format without timezone offsets.
   - Configure global bidirectional converters (`StringToOffsetDateTimeConverter` and `OffsetDateTimeToStringConverter`) in a `WebMvcConfigurer` to transparently parse and format dates using the dynamic application `ZoneId`.
5. **Deterministic Test Timestamp Construction**:
   - Provide static utility methods in a central utility class (e.g. `Utils.toOffset(year, month, day, hour, minute, zoneId)`) and expose them in `AbstractIntegrationTest` using `TimeZoneConfig.getZoneId()` so all test suites build reference timestamps consistently without DST drift.

---

## 6. JPA & Persistence Invariants

1. **JPA Model Entities Must NOT Be Java Records**:
   - Entities must remain mutable JavaBeans with public/protected no-argument constructors, getters, and setters (generated by lombok).
   - Java `record` types break Hibernate bytecode enhancement, lazy proxying, joined inheritance, and Spring `WebDataBinder`.
2. **Polymorphic Inheritance (`InheritanceType.JOINED`)**:
   - Model specialized domain subclasses extending a shared root entity using `@Inheritance(strategy = InheritanceType.JOINED)`.
   - Always declare `@DiscriminatorColumn` on the root and `@DiscriminatorValue` on concrete subclasses.
3. **Native Query DTO Projections**:
   - When mapping native SQL queries into DTOs via Spring Data / Hibernate, provide a single constructor whose parameter count and types match the projected columns to prevent instantiation and reflection errors.

---

## 7. Database Baseline & Dual-Track Migration Strategy

- **Baseline Schema Is Always Authoritative**:
  - Baseline scripts (`tables.sql`, `init.sql`, `schema-init.sql`) must **always reflect the single authoritative, latest target schema**.
  - New environments, Docker Compose initialization, and Testcontainers test suites instantiate the database directly from the complete baseline schema.
  - Fresh setups must never run legacy migration scripts sequentially.
- **Incremental Migrations Are Strictly for Existing / Production Databases**:
  - Migrations (`migration_YYYY-MM-DD[_N].sql`) exist solely to upgrade running databases without data loss.
- **Mandatory Transactional DDL (`BEGIN;` ... `COMMIT;`)**:
  - Every migration script must begin with `BEGIN;` and terminate with `COMMIT;`.
  - Non-transactional migration statements are strictly prohibited to ensure atomic rollback upon error.
- **Protocol for Schema Changes**:
  1. Update baseline schema files first (`tables.sql`, `init.sql`, `schema-init.sql`).
  2. Create a transactional incremental delta script (`migration_YYYY-MM-DD[_N].sql`) enclosed in `BEGIN; ... COMMIT;`.
  3. Verify against both clean initialization and migrated states.

---

## 8. Integration Testing & Testcontainers Standards

- **Shared Singleton Testcontainers Container**:
  - Integration tests must be named `*IT.java` and extend a shared `AbstractIntegrationTest`.
  - Use Spring Boot's `@ServiceConnection` on a static singleton database container pre-initialized with `schema-init.sql`.
  - **Never start independent container instances per test class**—reusing the singleton container dramatically reduces test suite execution time and prevents resource exhaustion.
- **Toolchain & Instrumentation Constraints**:
  - When running on early-access or bleeding-edge JDK versions, bypass incompatible bytecode instrumentation tasks during testing (e.g. `./gradlew test -x jacocoTestReport`).

---

## 9. Frontend Architecture & Bootstrap v6 Alpha Standards

1. **Bootstrap v6 Alpha Baseline**:
   - The UI strictly adheres to **Bootstrap v6 Alpha** (`bootstrap@6.0.0-alpha.1`) standards.
   - **Responsive Grid Prefix Notation**: Always use prefix breakpoint notation (`md:col-*`, `lg:col-*`, `sm:col-*`, `xl:col-*`) instead of legacy Bootstrap 5 infix classes (`col-md-*`, `col-lg-*`).
2. **Menus Strictly Replace Dropdowns & HTML `<select>` Inputs**:
   - **No Legacy Dropdowns**: Never use legacy Bootstrap 5 dropdown syntax (`data-bs-toggle="dropdown"`, `.dropdown-toggle`, `.dropdown-menu`, `.dropdown-item`, `.dropdown-divider`).
   - **No HTML `<select>` Inputs**: Never use native `<select class="form-select">` inputs in forms, filters, or views. They look dated and break UI consistency.
   - Strictly use Bootstrap v6 **Menus**:
     - Trigger: `<button class="btn-solid theme-primary|theme-secondary" type="button" data-bs-toggle="menu" aria-expanded="false">`. Do not include `.dropdown-toggle`.
     - Container: `.menu-container` with relative positioning (`position-relative`).
     - Menu elements: `<div class="menu">`, `<button type="button" class="menu-item">` (or `<a class="menu-item">`), `.menu-header`, `.menu-divider`, `.menu-end`.
     - Form Binding Pattern: Pair with `<input type="hidden" name="field" id="fieldInput">` and use `data-value` / `data-label` on `.menu-item` with a standard helper (e.g. `selectMenuItem(this, 'fieldInput', 'fieldLabel')`) to synchronize values without using untrusted Thymeleaf `th:onclick` string expressions. Optional fields start `disabled` when empty to bind `null` cleanly in Spring MVC.
3. **Drawers Replace Navbar Collapse**:
   - Responsive navigation uses `<dialog class="drawer">` with `data-bs-toggle="drawer"` and `.lg:navbar-expand`.
4. **Dialogs Replace Modals**:
   - Popups and modals must use native HTML5 `<dialog class="dialog">` toggled via `data-bs-toggle="dialog"` and `data-bs-dismiss="dialog"`.
5. **Theme Color Tokens**:
   - Buttons, alerts, and badges use Bootstrap v6 theme tokens: `.btn-solid.theme-primary`, `.btn-outline.theme-secondary`, `.alert.theme-success`, `.badge.theme-danger`.
   - Custom Simon's Life Manager (SLM) hero gradients must be scoped to `.ba-header.theme-*` to avoid overriding Bootstrap utility styles.
6. **Internationalization (German & English Always in Sync)**:
   - Every user-facing UI element, heading, label, notice, and validation message MUST be externalized into both [`messages_de.properties`](src/main/resources/messages_de.properties) (German, default locale, brand `vpi-monitor.de`) and [`messages.properties`](src/main/resources/messages.properties) (English, brand `cpi-monitor.org`) with exact key parity.
   - Never introduce hardcoded monolingual UI copy in Thymeleaf templates; always use `#{...}` expressions and locale-aware formatting (`@localeFormat`).

---

## 10. Security

- **Security by Design**: Never expose any sensitive data (like passwords, API keys, etc.) in plain text. Use environment variables or other secure storage mechanisms. In Spring Boot, use the `@ConfigurationProperties` annotation to inject environment variables into the application.
- **Password Security**: Never use default passwords. Always use strong, unique passwords for all services. Always user Argon2 for password hashing.
- **Input Validation**: Always validate user input to prevent SQL injection attacks. 
- **Output Encoding**: Always encode user output to prevent XSS attacks. 
- **Error Handling**: Never expose detailed error messages to the user. Use generic error messages and log the details to a secure location. 
- **Cross-Site Request Forgery (CSRF)**: Use CSRF tokens to prevent CSRF attacks. 
- **Session Management**: Use secure session management techniques to prevent session hijacking.
- **Access Control**: Use role-based access control to prevent unauthorized access to sensitive data.

---

## 11. AI Agent Communication & Interaction Rules

- **Concise & Decision-Focused**: Keep responses brief, structured, and focused on architectural decisions, results, and open questions.
- **Clickable File Links**: Always use GitHub-style markdown links with the `file://` scheme for every referenced file, class, and method (e.g. [`AbstractIntegrationTest.java`](file:///path/to/AbstractIntegrationTest.java)).
- **No Unsolicited Git Commits**: Never execute `git commit` commands automatically; staging and committing code is strictly reserved for the human user.
