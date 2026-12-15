package de.oberamsystems.vpimon.web;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.comparison.AdditionalCompensationType;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserProfileForm {

    private UUID id;

    private String name;

    private String description;

    private Integer startYear = 2020;

    private String startingAmount;

    private SalaryPeriod salaryPeriod = SalaryPeriod.ANNUAL;

    private String annualIncreasePct = "2.50";

    private AdditionalCompensationType additionalCompensationType = AdditionalCompensationType.EXTRA_MONTHS;

    private String additionalCompensationValue = "1.00";

    private String additionalCompensationLabel = "13th month salary";
}
