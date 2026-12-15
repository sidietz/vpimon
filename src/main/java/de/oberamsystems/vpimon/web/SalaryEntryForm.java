package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SalaryEntryForm {

    private UUID id;

    private String effectiveDate;

    private String amount;

    private SalaryPeriod salaryPeriod = SalaryPeriod.ANNUAL;

    private String label;
}
