package de.oberamsystems.vpimon.comparison;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "salary_profile_formula")
@DiscriminatorValue("FORMULA")
@PrimaryKeyJoinColumn(name = "id")
@Getter
@Setter
@NoArgsConstructor
public class FormulaSalaryProfile extends SalaryProfile {

    @Column(name = "start_year", nullable = false)
    private Integer startYear;

    @Column(name = "starting_amount", precision = 12, scale = 2, nullable = false)
    private BigDecimal startingAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_period", columnDefinition = "TEXT", nullable = false)
    private SalaryPeriod salaryPeriod;

    @Column(name = "annual_increase_pct", precision = 6, scale = 2, nullable = false)
    private BigDecimal annualIncreasePct;

    @Override
    public String getProfileKind() {
        return "FORMULA";
    }
}
