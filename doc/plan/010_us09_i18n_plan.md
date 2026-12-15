# Implementation Plan — US09: Internationalization (i18n) and Locale-Aware Formatting

**User Story:** [`US09-i18n.md`](../spec/US09-i18n.md)  
**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Internationalize `vpimon`'s Thymeleaf web UI and D3.js charts into **German (`de`, default)** and **English (`en`)** with:
1. Cookie-persisted locale resolution (`CookieLocaleResolver`, cookie `VPIMON_LANG`, default `Locale.GERMAN`).
2. A Bootstrap v6 **Menu** language switcher (`DE` / `EN`) in the navbar.
3. Strict locale-matching decimal separator parsing (`de`: `,` or integer only; `en`: `.` or integer only) on web forms, while keeping REST API (`/api/v1/**`) and CSV import/export strictly standard `.` decimal point.
4. Full UTF-8 message bundles (`messages_de.properties`, `messages.properties`) and locale-aware number, currency, percentage, month-name, and D3.js tooltip formatting.

---

## Proposed Changes

### 1. Locale Resolution & WebMvc Configuration (`de.oberamsystems.vpimon.config`)
- **[NEW] `WebI18nConfig.java`** (`@Configuration implements WebMvcConfigurer`):
  - `@Bean LocaleResolver localeResolver()`:
    - `CookieLocaleResolver("VPIMON_LANG")` with `setDefaultLocale(Locale.GERMAN)`, `setCookieMaxAge(Duration.ofDays(365))`, `setCookieHttpOnly(true)`, `setCookieSameSite("Lax")`, `setCookiePath("/")`.
  - `@Bean LocaleChangeInterceptor localeChangeInterceptor()`:
    - Parameter name `lang`, `setIgnoreInvalidLocale(true)`, normalized to supported languages (`de`, `en`; fallback `de`).
  - Registers `localeChangeInterceptor` in `addInterceptors(InterceptorRegistry)`.
- **[MODIFY] [`src/main/resources/application.properties`](../../src/main/resources/application.properties)**
  - `spring.messages.basename=messages`
  - `spring.messages.encoding=UTF-8`
  - `spring.messages.fallback-to-system-locale=false`
- **[NEW] `de.oberamsystems.vpimon.web.LocaleNumberParser`** (`@Component`):
  - `BigDecimal parseDecimal(String raw, Locale locale, String fieldLabel)`:
    - Rejects blank input.
    - When `de`: rejects `.`, accepts optional single `,` (e.g., `50000`, `4583,33`, `2,5`), converts `,` → `.` before `new BigDecimal(...)`.
    - When `en`: rejects `,`, accepts optional single `.` (e.g., `50000`, `4583.33`, `2.5`).
    - Rejects multiple separators or non-numeric characters with a localized message from `MessageSource`.
  - `String formatInputDecimal(BigDecimal value, Locale locale)` — formats editable form values using `,` in `de` and `.` in `en`.
  - `String formatCurrency(BigDecimal value, Locale locale)` and `String formatPercent(BigDecimal value, Locale locale)` — exposed as a Thymeleaf helper (`@i18nFmt` or `GlobalModelAttributes`) so templates render `50.000,00 €` / `12,34 %` in `de` and `50,000.00 €` / `12.34%` in `en` cleanly without brittle `#numbers.formatDecimal(..., 'COMMA', ..., 'POINT')` hardcoding.

---

### 2. Message Bundles (`src/main/resources/`)
- **[NEW] `src/main/resources/messages.properties`** (English)
- **[NEW] `src/main/resources/messages_de.properties`** (German — default)
  - Organized by prefix: `nav.*`, `footer.*`, `common.*`, `calculator.*`, `history.*`, `compare.*`, `auth.*`, `account.*`, `admin.*`, `error.*`, `validation.*`.

---

### 3. Controllers & Services Using Locale-Aware Parsing & Month Names
- **[MODIFY] [`GlobalModelAttributes.java`](../../src/main/java/de/oberamsystems/vpimon/web/GlobalModelAttributes.java)**
  - Expose `currentLang` (`de` / `en`) and `currentRequestPath` (safe servlet path without query params, for language switcher links `?lang=de` / `?lang=en`).
- **[MODIFY] [`CalculatorController.java`](../../src/main/java/de/oberamsystems/vpimon/web/CalculatorController.java)**
  - Use `Locale` parameter + `LocaleNumberParser` for `salary` input.
  - Render month names dynamically via `Month.of(m).getDisplayName(TextStyle.FULL, locale)` (`Januar`–`Dezember` vs. `January`–`December`).
- **[MODIFY] [`SalaryHistoryController.java`](../../src/main/java/de/oberamsystems/vpimon/web/SalaryHistoryController.java)**
  - Use `Locale` + `LocaleNumberParser` for `amount` input and edit-form formatting (`formatInputDecimal`).
  - Keep CSV export/import (`SalaryHistoryCsvService`) strictly standard `.` decimal point.
- **[MODIFY] [`ComparisonController.java`](../../src/main/java/de/oberamsystems/vpimon/web/ComparisonController.java)**
  - Use `Locale` + `LocaleNumberParser` for `startingAmount`, `annualIncreasePct`, and `additionalCompensationValue` input and edit-form formatting.
  - Keep CSV export/import (`SalaryProfileCsvService`) strictly standard `.` decimal point.

---

### 4. Thymeleaf Templates & CSP-Safe D3.js Charts
- **[MODIFY] [`src/main/resources/templates/fragments/navbar.html`](../../src/main/resources/templates/fragments/navbar.html)**
  - Externalize nav labels (`Calculator`/`Rechner`, `History`/`Verlauf`, `Compare`/`Vergleich`, `Account`/`Konto`, `Users`/`Benutzer`, `Sign In`/`Anmelden`, `Register`/`Registrieren`, `Sign Out`/`Abmelden`).
  - Add Bootstrap v6 **Menu** language switcher (`DE` / `EN`) linking to `?lang=de` and `?lang=en` on the current path (zero `<select>`).
- **[MODIFY] Core Templates** (`calculator.html`, `history.html`, `compare.html`, `login.html`, `register.html`, `account.html`, `forgot-password.html`, `reset-password.html`, `verify-email.html`, `resend-verification.html`, `admin/users.html`, `error.html`, `error/*.html`):
  - Set `<html th:lang="${#locale.language}">`.
  - Replace hardcoded strings with `#{...}` message keys.
  - Replace hardcoded `'COMMA'` / `'POINT'` `#numbers.formatDecimal` calls with locale-aware formatting (`@localeFormat.currency(...)`, `@localeFormat.percent(...)`, `@localeFormat.decimal(...)`).
- **[MODIFY] [`vpimon-history-chart.js`](../../src/main/resources/static/js/vpimon-history-chart.js) & [`vpimon-compare-chart.js`](../../src/main/resources/static/js/vpimon-compare-chart.js)**
  - Detect locale from `document.documentElement.lang === "de" ? "de-DE" : "en-US"` for `Intl.NumberFormat` currency/axis formatting.
  - Read translated tooltip labels from `data-label-*` attributes on the chart container (100% CSP-safe).

---

### 5. Testing & Living Documentation
- **[NEW] `src/test/java/de/oberamsystems/vpimon/web/I18nWebIT.java`** (extending `AbstractIntegrationTest`, `MockMvc`):
  - Default request (no cookie) renders German (`lang="de"`, `Januar`, German headings, `50.000,00 €` formatting).
  - `?lang=en` sets `VPIMON_LANG=en` cookie and renders English (`lang="en"`, `January`, `50,000.00 €`); subsequent request with that cookie retains `en` without `?lang`.
  - Strict decimal separator enforcement:
    - In `de`: `salary=4500,50` and `salary=50000` succeed; `salary=4500.50` is rejected with a German validation error.
    - In `en`: `salary=4500.50` and `salary=50000` succeed; `salary=4500,50` is rejected with an English validation error.
  - Same strict decimal enforcement verified on `/history` and `/compare/profiles` (e.g., `2,5` in `de`, `2.5` in `en`).
  - Zero `<select>` tags in navbar language switcher and all views.
- **[UPDATE] Existing Web ITs** (`CalculatorControllerIT`, `SalaryHistoryWebIT`, `ComparisonWebIT`, `SecurityIntegrationIT`, `UserManagementWebIT`):
  - Update assertions / pass `Cookie("VPIMON_LANG", "en")` where tests specifically check English strings or `.` decimal inputs, so the entire suite passes cleanly with `de` as default!
- **Living Documentation (`AGENTS.md` §1–3)**:
  - Update [`CHANGELOG.md`](../../CHANGELOG.md), [`README.md`](../../README.md), create `doc/adr/007_i18n_cookie_locale_and_strict_decimal_parsing.md`, update [`DECISIONS.md`](../../DECISIONS.md), and mark `US09` & plan `010` as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to verify all unit and PostgreSQL 18 Testcontainers integration tests pass.
- Verify both `messages.properties` and `messages_de.properties` contain identical key sets (checked via a unit test in `I18nWebIT`!).
