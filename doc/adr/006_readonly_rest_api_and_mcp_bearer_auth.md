# ADR 006: Read-Only Public REST API and Bearer-Authenticated Spring AI MCP Server

## Status
Accepted

## Context
Programmatic clients and AI assistants needed access to `vpimon`'s Destatis VPI summaries and inflation-adjusted salary calculations without scraping HTML templates. At the same time, exposing user-owned salary histories or profiles via REST CRUD would introduce an unnecessary attack surface and require token/session auth complexity on the public API, whereas MCP endpoints should remain gated so only authorized AI clients can invoke server tools.

## Decision
1. **Strictly Read-Only Public REST API (`/api/v1/vpi`, `/api/v1/calculate`)**:
   - Exposed only `GET` endpoints via `VpiRestController` backed by a shared read-only `VpiQueryService`.
   - Zero mutating or CRUD endpoints are exposed under `/api/v1/**`; `SecurityConfig` permits only `HttpMethod.GET` on `/api/v1/vpi` and `/api/v1/calculate`, so non-GET requests are rejected.
   - Standardized error responses via `ApiExceptionHandler` returning RFC 9457 `ProblemDetail` (`400` for validation/parameter errors, `404` for unavailable VPI data, generic `500` without internal details).
2. **Bearer-Token-Authenticated Spring AI MCP Server (`/mcp`)**:
   - Registered read-only `@Tool` methods (`calculate_inflation_adjusted_salary`, `get_vpi_summary`) in `VpimonMcpTools` via `MethodToolCallbackProvider` (`McpToolsConfig`), reusing `VpiQueryService`.
   - Configured a dedicated stateless `@Order(1)` `SecurityFilterChain` matching `/mcp`, `/mcp/**`, and `/sse` with `McpBearerTokenFilter`:
     - Reads `vpimon.mcp.bearer-token` from `VPIMON_MCP_BEARER_TOKEN` via `@ConfigurationProperties` (`McpAuthProperties`), with no hardcoded default.
     - Validates `Authorization: Bearer <token>` using constant-time byte comparison (`MessageDigest.isEqual`).
     - Fails closed (`401 Unauthorized` + `WWW-Authenticate: Bearer` + `application/problem+json`) whenever `VPIMON_MCP_BEARER_TOKEN` is unset or blank.
   - Browser routes remain isolated on the `@Order(2)` stateful, CSRF-protected `SecurityFilterChain`.

## Consequences & Trade-offs
- **Benefits**: Zero credential overhead for public read-only VPI/calculator queries, strict isolation between stateful browser CSRF protection and stateless MCP Bearer authentication, and fail-closed MCP security by default.
- **Trade-offs**: Uses a single static Bearer token configured via environment variable; rotating the token requires updating `VPIMON_MCP_BEARER_TOKEN` and restarting the application.
