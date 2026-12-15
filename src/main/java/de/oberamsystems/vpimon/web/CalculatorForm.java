package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CalculatorForm {

    private String salary;

    private SalaryPeriod salaryPeriod = SalaryPeriod.ANNUAL;

    private Integer baseYear;

    private Short baseMonth;

    private Integer targetYear;

    private Short targetMonth;
}
