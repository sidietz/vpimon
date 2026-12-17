# Implementation Plan — US08: Read-Only REST API and Bearer-Authenticated MCP Server

**User Story:** [`US08-rest-api-and-mcp-tools.md`](../spec/US08-rest-api-and-mcp-tools.md)  
**Date:** 2026-12-15  
**Status:** Implemented (v0.0.1)

## Goal
Expose `vpimon`'s VPI lookup and inflation-adjusted salary calculation engine as:
1. A **strictly read-only, public JSON REST API** (`/api/v1/vpi`, `/api/v1/calculate`) with RFC 9457 `ProblemDetail` error handling and zero mutating/CRUD endpoints.
2. A **Bearer-token-authenticated Spring AI MCP Server** (`spring-ai-starter-mcp-server-webmvc`) exposing read-only `@Tool` methods (`calculate_inflation_adjusted_salary`, `get_vpi_summary`), fail-closed when `VPIMON_MCP_BEARER_TOKEN` is unset.

All security and configuration details follow [`AGENTS.md`](../../AGENTS.md) §10 (no hardcoded secrets, `@ConfigurationProperties`, constant-time token comparison, generic error responses).

---

## Proposed Changes

### 1. Configuration & Properties
- **[NEW] `de.oberamsystems.vpimon.config.McpAuthProperties`** (`@ConfigurationProperties(prefix = "vpimon.mcp")`)
  - `String bearerToken` (default empty — fail-closed when blank).
- **[MODIFY] [`src/main/resources/application.properties`](../../src/main/resources/application.properties)**
  - Add `vpimon.mcp.bearer-token=${VPIMON_MCP_BEARER_TOKEN:}`.
  - Configure Spring AI MCP Server metadata (`spring.ai.mcp.server.name=vpimon`, `spring.ai.mcp.server.version=0.0.1`, `spring.ai.mcp.server.protocol=STREAMABLE`, endpoint `/mcp`).
- **[MODIFY] [`.env.example`](../../.env.example)**
  - Document `VPIMON_MCP_BEARER_TOKEN=` (optional; leave empty to keep MCP endpoints closed).

---

### 2. Dual `SecurityFilterChain` Architecture (`SecurityConfig`)
- **[NEW] `de.oberamsystems.vpimon.security.McpBearerTokenFilter`** (`OncePerRequestFilter`)
  - Extracts `Authorization: Bearer <token>`.
  - Compares against `McpAuthProperties.getBearerToken()` using constant-time `MessageDigest.isEqual(...)` on UTF-8 bytes.
  - Fails closed (`401 Unauthorized` with `WWW-Authenticate: Bearer` and generic JSON `ProblemDetail`) whenever the configured token is blank, the header is missing/malformed, or the token does not match.
  - On match, populates `SecurityContextHolder` with an authenticated `ROLE_MCP` principal for the request.
- **[MODIFY] [`src/main/java/de/oberamsystems/vpimon/config/SecurityConfig.java`](../../src/main/java/de/oberamsystems/vpimon/config/SecurityConfig.java)**
  - Add `@Bean @Order(1) SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http, McpAuthProperties mcpAuthProperties)`:
    - `securityMatcher("/mcp", "/mcp/**", "/sse")`
    - `SessionCreationPolicy.STATELESS`
    - CSRF disabled strictly for this stateless Bearer-token chain
    - Registers `McpBearerTokenFilter` before `UsernamePasswordAuthenticationFilter`
    - Requires `.anyRequest().hasRole("MCP")`
  - Update existing `@Bean @Order(2) SecurityFilterChain securityFilterChain(...)`:
    - Permit `HttpMethod.GET` on `"/api/v1/vpi"` and `"/api/v1/calculate"` only (strictly read-only; any `POST`/`PUT`/`DELETE` to `/api/**` remains denied/authenticated).

---

### 3. Read-Only REST API (`de.oberamsystems.vpimon.api`)
- **[NEW] Response DTOs (Java records)**:
  - `VpiApiResponse` (`countryCode`, `baseYear`, `earliestYear`, `latestYear`, `latestMonth`, `annualSummaries`, `monthlyEntries`)
  - `VpiMonthDto` (`year`, `month`, `vpiValue`, `momChangePct`)
  - `SalaryCalculationApiResponse` (maps `SalaryCalculationResult` cleanly with explicit fields: `countryCode`, `salaryPeriod`, `baseSalary`, `baseAnnualSalary`, `adjustedSalary`, `adjustedAnnualSalary`, `absoluteChange`, `cumulativeInflationPct`, `annualizedInflationPct`, `baseVpi`, `targetVpi`, `basePartialYear`, `targetPartialYear`, `baseSalaryDm`, `adjustedSalaryDm`)
- **[NEW] `VpiRestController`** (`@RestController`, `@RequestMapping("/api/v1")`):
  - `GET /api/v1/vpi` (`@RequestParam(required = false) Integer year`, `@RequestParam(required = false) String countryCode`)
  - `GET /api/v1/calculate` (`@RequestParam BigDecimal salary`, `@RequestParam int baseYear`, `@RequestParam(required = false) Integer baseMonth`, `@RequestParam(required = false) Integer targetYear`, `@RequestParam(required = false) Integer targetMonth`, `@RequestParam(required = false) SalaryPeriod period`, `@RequestParam(required = false) String countryCode`)
- **[NEW] `ApiExceptionHandler`** (`@RestControllerAdvice(assignableTypes = VpiRestController.class)`):
  - Maps `InvalidCalculationRequestException`, `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException` → `400 Bad Request` RFC 9457 `ProblemDetail`.
  - Maps `VpiDataUnavailableException` → `404 Not Found` RFC 9457 `ProblemDetail`.
  - Maps unexpected exceptions → generic `500 Internal Server Error` `ProblemDetail` (no stack trace or internal detail exposure).

---

### 4. Spring AI MCP Server Tools (`de.oberamsystems.vpimon.mcp`)
- **[NEW] `VpimonMcpTools`** (`@Service`):
  - `@Tool(name = "calculate_inflation_adjusted_salary", description = "...")` — delegates to `InflationCalculatorService.calculate(...)` and returns `SalaryCalculationApiResponse`.
  - `@Tool(name = "get_vpi_summary", description = "...")` — delegates to `InflationCalculatorService.getAvailableRange(...)` and `VpiEntryRepository` to return annual averages and optional single-year monthly breakdown (`VpiApiResponse`).
- **[NEW] `McpToolsConfig`** (`@Configuration`):
  - Registers `ToolCallbackProvider` via `MethodToolCallbackProvider.builder().toolObjects(vpimonMcpTools).build()`.

---

### 5. Testing & Living Documentation
- **[NEW] `src/test/java/de/oberamsystems/vpimon/api/VpiRestControllerIT.java`** (extending `AbstractIntegrationTest`, `MockMvc`):
  - `GET /api/v1/vpi` (full annual summaries & `?year=2024` monthly entries).
  - `GET /api/v1/calculate` (annual, monthly, specific month, partial-year 2026, pre-2002 DM).
  - `400` and `404` RFC 9457 `ProblemDetail` responses for invalid salary/year/country.
  - Non-GET requests (`POST`/`DELETE` to `/api/v1/vpi`) are rejected (read-only guarantee).
- **[NEW] `src/test/java/de/oberamsystems/vpimon/mcp/VpimonMcpIT.java`** (extending `AbstractIntegrationTest`, `MockMvc`):
  - Direct invocation tests for `VpimonMcpTools.calculateInflationAdjustedSalary(...)` and `VpimonMcpTools.getVpiSummary(...)`.
  - Bearer auth tests via MockMvc (`@TestPropertySource(properties = "vpimon.mcp.bearer-token=test-mcp-secret-token")`):
    - Missing `Authorization` header → `401 Unauthorized`
    - Wrong Bearer token → `401 Unauthorized`
    - Valid Bearer token → passes security filter (reaches MCP endpoint, not `401`/`403`)
  - Separate test verifying fail-closed `401 Unauthorized` when `vpimon.mcp.bearer-token` is blank.
- **Living Documentation (`AGENTS.md` §1–3)**:
  - Update [`CHANGELOG.md`](../../CHANGELOG.md), [`README.md`](../../README.md), create `doc/adr/006_readonly_rest_api_and_mcp_bearer_auth.md`, update [`DECISIONS.md`](../../DECISIONS.md), and mark `US08` and plan `009` as **Implemented**.

---

## Verification Plan
- Run `./gradlew test` to verify all unit and PostgreSQL 18 Testcontainers integration tests pass.
