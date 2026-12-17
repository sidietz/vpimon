package de.oberamsystems.vpimon.api;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class VpiRestController {

    private final VpiQueryService vpiQueryService;

    @GetMapping("/vpi")
    public VpiApiResponse getVpi(
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "countryCode", required = false) String countryCode) {
        return vpiQueryService.getVpiSummary(countryCode, year);
    }

    @GetMapping("/calculate")
    public SalaryCalculationApiResponse calculate(
            @RequestParam(name = "salary") BigDecimal salary,
            @RequestParam(name = "baseYear") Integer baseYear,
            @RequestParam(name = "baseMonth", required = false) Integer baseMonth,
            @RequestParam(name = "targetYear", required = false) Integer targetYear,
            @RequestParam(name = "targetMonth", required = false) Integer targetMonth,
            @RequestParam(name = "period", required = false) SalaryPeriod period,
            @RequestParam(name = "countryCode", required = false) String countryCode) {
        return vpiQueryService.calculate(salary, baseYear, baseMonth, targetYear, targetMonth, period, countryCode);
    }
}
