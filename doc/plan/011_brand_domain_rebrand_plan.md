# Implementation Plan — Brand Domain Localization (`cpi-monitor.org` / `vpi-monitor.de`)

**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Replace all user-facing `vpimon` brand occurrences in the i18n message bundles with the newly secured domains:
- English ([`messages.properties`](../../src/main/resources/messages.properties)): **`cpi-monitor.org`**
- German ([`messages_de.properties`](../../src/main/resources/messages_de.properties)): **`vpi-monitor.de`**

Keep all Java package names (`de.oberamsystems.vpimon`), Spring application/property prefixes, and internal technical identifiers unchanged.

---

## Proposed Changes

1. **[MODIFY] [`src/main/resources/messages.properties`](../../src/main/resources/messages.properties)**
   - Add `nav.brand=cpi-monitor.org`.
   - Replace all 18 occurrences of `vpimon` (`footer.brand`, page `*.title` keys, and `compare.importDialogBody`) with `cpi-monitor.org`.
2. **[MODIFY] [`src/main/resources/messages_de.properties`](../../src/main/resources/messages_de.properties)**
   - Add `nav.brand=vpi-monitor.de`.
   - Replace all 17 occurrences of `vpimon` (`footer.brand` and page `*.title` keys) with `vpi-monitor.de`.
3. **[MODIFY] [`src/main/resources/templates/fragments/navbar.html`](../../src/main/resources/templates/fragments/navbar.html)**
   - Replace the hardcoded `vpimon` navbar brand and mobile drawer brand text with `th:text="#{nav.brand}"` so the header renders `vpi-monitor.de` in German and `cpi-monitor.org` in English.
4. **[MODIFY] [`src/test/java/de/oberamsystems/vpimon/web/I18nWebIT.java`](../../src/test/java/de/oberamsystems/vpimon/web/I18nWebIT.java)**
   - Assert `vpi-monitor.de` is rendered in default German (`de`) and `cpi-monitor.org` is rendered in English (`en`), while maintaining exact key parity between `messages.properties` and `messages_de.properties`.
5. **[MODIFY] [`CHANGELOG.md`](../../CHANGELOG.md)**
   - Record the localized brand update under `### Changed` in `## [0.0.1]`.

---

## Verification Plan
- Run `./gradlew test` to verify all unit and PostgreSQL 18 Testcontainers integration tests pass.
