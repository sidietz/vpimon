package de.oberamsystems.vpimon.comparison;

import de.oberamsystems.vpimon.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.DiscriminatorType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "salary_profile")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(
        name = "profile_kind",
        discriminatorType = DiscriminatorType.STRING,
        columnDefinition = "TEXT")
@Getter
@Setter
@NoArgsConstructor
public abstract class SalaryProfile {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", columnDefinition = "TEXT", nullable = false)
    private ProfileScope scope;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;

    @Column(name = "country_code", columnDefinition = "TEXT", nullable = false)
    private String countryCode;

    @Column(name = "code", columnDefinition = "TEXT")
    private String code;

    @Column(name = "name", columnDefinition = "TEXT", nullable = false)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "additional_compensation_type", columnDefinition = "TEXT", nullable = false)
    private AdditionalCompensationType additionalCompensationType = AdditionalCompensationType.EXTRA_MONTHS;

    @Column(name = "additional_compensation_value", precision = 12, scale = 2, nullable = false)
    private BigDecimal additionalCompensationValue = new BigDecimal("1.00");

    @Column(name = "additional_compensation_label", columnDefinition = "TEXT")
    private String additionalCompensationLabel;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public abstract String getProfileKind();
}
