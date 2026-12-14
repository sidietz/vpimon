package de.oberamsystems.vpimon.vpi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(
        name = "vpi_entry",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_vpi_entry_country_year_month",
                columnNames = {"country_code", "year", "month"}))
@Getter
@Setter
@NoArgsConstructor
public class VpiEntry {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "country_code", columnDefinition = "TEXT", nullable = false)
    private String countryCode;

    @Column(name = "year", nullable = false)
    private int year;

    @Column(name = "month", nullable = false)
    private short month;

    @Column(name = "vpi_value", precision = 8, scale = 2)
    private BigDecimal vpiValue;

    @Column(name = "mom_change_pct", precision = 6, scale = 2)
    private BigDecimal momChangePct;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
