package de.oberamsystems.vpimon.tariff;

import de.oberamsystems.vpimon.calculator.SalaryPeriod;
import de.oberamsystems.vpimon.comparison.AdditionalCompensationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "tariff_table")
@Getter
@Setter
@NoArgsConstructor
public class TariffTable {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "table_code", columnDefinition = "TEXT", nullable = false, unique = true)
    private String tableCode;

    @Column(name = "profile", columnDefinition = "TEXT", nullable = false)
    private String profile;

    @Column(name = "name", columnDefinition = "TEXT", nullable = false)
    private String name;

    @Column(name = "region", columnDefinition = "TEXT", nullable = false)
    private String region;

    @Column(name = "country_code", columnDefinition = "TEXT", nullable = false)
    private String countryCode;

    @Column(name = "currency", columnDefinition = "TEXT", nullable = false)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "salary_period", columnDefinition = "TEXT", nullable = false)
    private SalaryPeriod salaryPeriod;

    @Enumerated(EnumType.STRING)
    @Column(name = "additional_compensation_type", columnDefinition = "TEXT", nullable = false)
    private AdditionalCompensationType additionalCompensationType = AdditionalCompensationType.EXTRA_MONTHS;

    @Column(name = "additional_compensation_value", precision = 12, scale = 2, nullable = false)
    private BigDecimal additionalCompensationValue = new BigDecimal("1.00");

    @Column(name = "additional_compensation_label", columnDefinition = "TEXT")
    private String additionalCompensationLabel;

    @Column(name = "source", columnDefinition = "TEXT")
    private String source;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
