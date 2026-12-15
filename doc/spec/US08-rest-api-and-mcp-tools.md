# US08: Read-Only REST API and Bearer-Authenticated MCP Server

**Status:** Ready for Implementation  
**Priority:** Medium

## User Story
As a **developer or AI assistant**, I want to query German VPI data and calculate inflation-adjusted salaries via public read-only JSON REST endpoints and Bearer-token-authenticated Spring AI MCP tools so that `vpimon` can be safely integrated into external scripts, dashboards, or LLM workflows.

## Context
- `spring-ai-starter-mcp-server-webmvc` (`2.1.0`) is already included in [`build.gradle`](../../build.gradle).
- Exposing the core calculation and VPI lookup services (from [`US01`](US01-load-vpi-data.md) & [`US02`](US02-calculate-inflation-adjusted-salary.md)) as read-only REST endpoints and `@Tool`-annotated MCP tools requires minimal boilerplate while preserving strict security boundaries ([`US04`](US04-authentication-and-security.md), [`AGENTS.md`](../../AGENTS.md) §10).

## Acceptance Criteria
1. **Read-Only Public REST API (`/api/v1/...`)**:
   - Strictly **read-only** (`GET` only): no `POST`/`PUT`/`PATCH`/`DELETE` or CRUD endpoints for user-owned salary histories (`US06`) or profiles (`US10`).
   - Publicly accessible without login (matching `GET /` calculator visibility):
     - `GET /api/v1/vpi`: Returns available year range, base year (`2020 = 100`), annual VPI summaries, and (when `?year=<yyyy>` is supplied) monthly VPI entries; optional `?countryCode=DE`.
     - `GET /api/v1/calculate`: Accepts `salary`, `baseYear`, optional `baseMonth`, optional `targetYear`, optional `targetMonth`, optional `period` (`ANNUAL`/`MONTHLY`, default `ANNUAL`), and optional `countryCode` (default `DE`); returns structured JSON with adjusted salary, cumulative inflation %, CAGR %, base/target VPI points, partial-year metadata, and pre-2002 DM equivalents.
   - Consistent RFC 9457 `ProblemDetail` JSON error responses for validation errors (`400 Bad Request`) and missing VPI data (`404 Not Found`), with no stack traces or internal details leaked.
2. **Bearer-Authenticated Spring AI MCP Server**:
   - Exposes read-only MCP tools via `spring-ai-starter-mcp-server-webmvc`:
     - `calculate_inflation_adjusted_salary`: Computes the inflation-adjusted salary, cumulative/annualized inflation, VPI values, and partial-year metadata between two years/months.
     - `get_vpi_summary`: Retrieves VPI (`2020 = 100`) available range, annual averages, or monthly breakdown for a given year/range.
   - **Bearer Token Security (`AGENTS.md` §10)**:
     - Token is configured exclusively via `@ConfigurationProperties` (`vpimon.mcp.bearer-token` bound to `VPIMON_MCP_BEARER_TOKEN`) with **no hardcoded default**.
     - Protected by a dedicated stateless `SecurityFilterChain` (`@Order(1)`) covering MCP endpoints (`/mcp`, `/mcp/**`, `/sse`), validating `Authorization: Bearer <token>` using constant-time byte comparison (`MessageDigest.isEqual`).
     - **Fail-closed**: If `VPIMON_MCP_BEARER_TOKEN` is unset or blank, all MCP requests are rejected with `401 Unauthorized`.
     - Browser web endpoints remain on the existing stateful, CSRF-protected `SecurityFilterChain`.
3. **Verification**:
   - Integration tests (`*IT.java`) verify:
     - Public `GET /api/v1/vpi` and `GET /api/v1/calculate` responses (valid requests, monthly/partial-year/pre-2002 DM cases, `400`/`404` `ProblemDetail` responses, and `405`/`403` rejection of mutating methods).
     - MCP Bearer auth: missing/invalid token returns `401 Unauthorized`, blank configured token fails closed with `401`, valid Bearer token authorizes MCP endpoint access.
     - Direct and endpoint-level invocation of `calculate_inflation_adjusted_salary` and `get_vpi_summary` MCP tools.

## Resolved Decisions
1. **REST API scope**: Strictly read-only (`GET /api/v1/vpi` and `GET /api/v1/calculate`), publicly accessible without authentication; no CRUD or mutating endpoints.
2. **MCP Authentication**: Stateless HTTP `Authorization: Bearer <token>` configured via `VPIMON_MCP_BEARER_TOKEN` (fail-closed when unset; constant-time comparison).
3. **MCP Transport**: HTTP transport (Streamable HTTP `/mcp` / SSE `/sse`) provided by `spring-ai-starter-mcp-server-webmvc`, enabled by default and gated by Bearer token auth.
