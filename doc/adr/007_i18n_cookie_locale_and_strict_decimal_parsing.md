# ADR 007: Cookie-Persisted i18n (`de` Default) and Strict Locale-Matching Decimal Parsing

## Status
Accepted

## Context
`vpimon` targets German Destatis VPI users first while supporting English-speaking users. Relying on `Accept-Language` alone caused inconsistent language switching for anonymous users, and accepting mixed `.`/`,` decimal separators created ambiguity between German thousands grouping (`1.000`) and English decimal points (`1.00`).

## Decision
1. **Cookie-Persisted Locale Resolution (`WebI18nConfig`)**:
   - Configured `CookieLocaleResolver` (`VPIMON_LANG`, `HttpOnly=true`, `SameSite=Lax`, 365-day TTL) with `Locale.GERMAN` (`de`) as the default locale (ignoring ambiguous browser `Accept-Language` headers when no cookie is set).
   - Configured `LocaleChangeInterceptor` (`?lang=de` / `?lang=en`) normalizing unsupported language codes to `de`, exposed via a Bootstrap v6 Menu in `templates/fragments/navbar.html`.
2. **Strict Locale-Matching Decimal Parsing (`LocaleNumberParser`)**:
   - Web form inputs strictly accept only the active locale's decimal separator or integers with no decimal separator (`de`: `,` or integer, rejecting `.`; `en`: `.` or integer, rejecting `,`), preventing silent misinterpretation of thousands separators.
   - Machine-readable interfaces (REST API `/api/v1/**`, MCP tools, and CSV import/export) remain strictly locale-independent using standard `.` decimal points.
3. **UTF-8 Message Bundles & CSP-Safe Locale-Aware Charts**:
   - Externalized UI copy into `messages_de.properties` and `messages.properties` (verified for identical key parity in `I18nWebIT`), using `{0,number,#}` for ungrouped year placeholders.
   - D3.js charts read `document.documentElement.lang` (`de-DE` / `en-US`) for `Intl.NumberFormat` and translated `data-label-*` attributes on chart containers without violating strict `'self'` CSP.

## Consequences & Trade-offs
- **Benefits**: Consistent German-first UX, cross-session persistence for anonymous and logged-in users, zero silent numeric parsing ambiguity, and clean separation between human UI formatting and machine-readable API/CSV formats.
- **Trade-offs**: Users entering numbers in the opposite locale's decimal convention receive an explicit localized validation error rather than auto-conversion.
