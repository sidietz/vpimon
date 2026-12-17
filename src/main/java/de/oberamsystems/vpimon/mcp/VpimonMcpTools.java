package de.oberamsystems.vpimon.mcp;

import de.oberamsystems.vpimon.api.SalaryCalculationApiResponse;
import de.oberamsystems.vpimon.api.VpiApiResponse;
import de.oberamsystems.vpimon.api.VpiQueryService;
import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class VpimonMcpTools {

    private final VpiQueryService vpiQueryService;

    @Tool(
            name = "calculate_inflation_adjusted_salary",
            description = "Calculate the inflation-adjusted salary in Germany (or another supported country) "
                    + "between a base year/month and target year/month using official Destatis VPI (2020 = 100). "
                    + "Returns adjusted salary, cumulative inflation %, annualized CAGR %, VPI points, and partial-year metadata.")
    public SalaryCalculationApiResponse calculateInflationAdjustedSalary(
            @ToolParam(description = "Original gross salary in EUR (must be greater than 0)") BigDecimal salary,
            @ToolParam(description = "Base year (e.g., 2015, available 1991-2026)") int baseYear,
            @ToolParam(description = "Optional base month (1-12); omit to use the annual average VPI", required = false)
                    Integer baseMonth,
            @ToolParam(description = "Optional target year; omit to default to the latest published VPI year", required = false)
                    Integer targetYear,
            @ToolParam(description = "Optional target month (1-12); omit to use the target year's average VPI", required = false)
                    Integer targetMonth,
            @ToolParam(description = "Salary period: ANNUAL or MONTHLY (defaults to ANNUAL)", required = false)
                    SalaryPeriod period,
            @ToolParam(description = "Optional 2-letter ISO country code (defaults to DE)", required = false)
                    String countryCode) {
        return vpiQueryService.calculate(salary, baseYear, baseMonth, targetYear, targetMonth, period, countryCode);
    }

    @Tool(
            name = "get_vpi_summary",
            description = "Retrieve Consumer Price Index (VPI, base 2020 = 100) data including available year range, "
                    + "annual averages, and (when a specific year is provided) monthly VPI values and month-over-month changes.")
    public VpiApiResponse getVpiSummary(
            @ToolParam(description = "Optional year (e.g., 2024) to fetch its monthly breakdown; omit for all annual averages", required = false)
                    Integer year,
            @ToolParam(description = "Optional 2-letter ISO country code (defaults to DE)", required = false)
                    String countryCode) {
        return vpiQueryService.getVpiSummary(countryCode, year);
    }
}
