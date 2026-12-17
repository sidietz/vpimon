# Implementation Plan — Anonymous Account Features Callout on Calculator (`/`)

**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Add a clean, Bootstrap v6 Alpha feature-callout section directly **below** the Salary Parameters form and Results panel on [`calculator.html`](../../src/main/resources/templates/calculator.html) (`GET /`), visible **only to non-logged-in users** (`sec:authorize="isAnonymous()"`), explaining the option to create an account and naming the additional features unlocked upon sign-in.

---

## Proposed Changes

1. **[MODIFY] [`src/main/resources/templates/calculator.html`](../../src/main/resources/templates/calculator.html)**
   - Add `xmlns:sec="http://www.thymeleaf.org/extras/spring-security"` to the `<html>` root element.
   - Add a `<section class="card shadow-sm mt-4" sec:authorize="isAnonymous()">` directly below the main `<div class="row g-4">` (Salary Parameters + Results Panel):
     - Heading & intro copy explaining that the basic calculator works without an account, while creating a free account unlocks additional personal tracking and benchmarking tools.
     - 3-column Bootstrap v6 prefix-grid feature highlights (`col-12 md:col-4`):
       1. **Personal Salary History & Progression** — Save multi-year salary milestones and visualize nominal salary vs. inflation-adjusted purchasing power with interactive D3.js charts.
       2. **Salary Profile Comparison** — Benchmark your salary history against system-wide German reference profiles (German A10, TVöD E12, IG Metall EG8) or custom growth profiles with configurable yearly `%` increases and additional compensation (e.g., 13th month salary).
       3. **CSV Import & Export** — Back up, transfer, or edit your salary history and custom salary profiles via portable UTF-8 CSV files.
     - Action buttons:
       - `th:if="${registrationEnabled}"` → **Create Account** (`th:href="@{/register}"`, `.btn-solid.theme-primary`)
       - **Sign In** (`th:href="@{/login}"`, `.btn-outline.theme-secondary`)
2. **[MODIFY] [`src/main/resources/messages.properties`](../../src/main/resources/messages.properties) & [`src/main/resources/messages_de.properties`](../../src/main/resources/messages_de.properties)**
   - Add matching `calculator.accountCta.*` keys in English (`cpi-monitor.org`) and German (`vpi-monitor.de`) maintaining exact key parity.
3. **[MODIFY] [`AGENTS.md`](../../AGENTS.md)**
   - Add a concise **Internationalization (`de` & `en`)** rule under Frontend / UI standards requiring that all user-facing UI copy, labels, notices, and validation messages are always externalized and maintained in both **German** (`messages_de.properties`, default, brand `vpi-monitor.de`) and **English** (`messages.properties`, brand `cpi-monitor.org`) with identical key parity (verified by `I18nWebIT`).
4. **[MODIFY] [`src/test/java/de/oberamsystems/vpimon/web/CalculatorControllerIT.java`](../../src/test/java/de/oberamsystems/vpimon/web/CalculatorControllerIT.java)**
   - Verify anonymous `GET /` displays the account features callout (in both German default and English via `VPIMON_LANG=en` cookie, with named features and `/register` CTA) and authenticated `GET /` does **not** render the callout.
5. **[MODIFY] [`CHANGELOG.md`](../../CHANGELOG.md)**
   - Document the new anonymous account-features callout under `### Added` in `## [0.0.1]`.

---

## Verification Plan
- Run `./gradlew test` to verify all unit and PostgreSQL 18 Testcontainers integration tests pass (including `I18nWebIT` message bundle key-parity check).
