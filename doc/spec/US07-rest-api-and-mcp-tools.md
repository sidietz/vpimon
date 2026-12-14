# US07: REST API and MCP Server Integration

**Status:** Draft — Pending User Refinement  
**Priority:** Low / Optional

## User Story
As a **developer or AI assistant**, I want to query German VPI data and calculate inflation-adjusted salaries via JSON REST endpoints and Spring AI MCP tools so that `vpimon` can be integrated into external scripts, dashboards, or LLM workflows.

## Context
- `spring-ai-starter-mcp-server-webmvc` is already included in [`build.gradle`](../../build.gradle).
- Exposing the core calculation and VPI lookup services (from `US01` & `US02`) as both REST endpoints and `@Tool`-annotated MCP tools requires minimal boilerplate while unlocking programmatic and AI-assisted usage.

## Acceptance Criteria
1. **REST API (`/api/v1/...`)**:
   - `GET /api/v1/vpi`: Returns available year range, base year (`2020=100`), and annual/monthly VPI entries (filterable by `year`).
   - `GET /api/v1/calculate`: Accepts `salary`, `baseYear`, optional `baseMonth`, optional `targetYear`, optional `targetMonth`; returns structured JSON with adjusted salary, inflation %, VPI values, and partial-year metadata.
   - Consistent RFC 9457 `ProblemDetail` JSON error responses for validation errors (`400`) and missing data (`404`).
2. **Spring AI MCP Server Tools**:
   - `calculate_inflation_adjusted_salary`: Computes the inflation-adjusted salary and cumulative/annualized inflation between two years/months in Germany.
   - `get_vpi_summary`: Retrieves the German VPI (`2020=100`) for a given year (annual average + monthly values) or year range.
   - Clear tool descriptions and parameter schemas so MCP clients invoke them accurately.
3. **Verification**:
   - Integration tests (`*IT.java`) verify REST endpoints (valid requests, edge cases, error responses) and MCP tool invocation.

## Open Questions for Refinement
- Is the MCP server intended for local stdio/SSE/Streamable-HTTP use with an AI client, and do you want it enabled by default or behind a Spring profile?
- Should the REST API also expose CRUD endpoints for saved salary histories (`US04`), or keep `/api/v1` focused on read-only VPI & calculation?
