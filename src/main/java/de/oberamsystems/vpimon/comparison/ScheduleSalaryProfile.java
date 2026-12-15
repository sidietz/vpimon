package de.oberamsystems.vpimon.comparison;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "salary_profile_schedule")
@DiscriminatorValue("SCHEDULE")
@PrimaryKeyJoinColumn(name = "id")
@Getter
@Setter
@NoArgsConstructor
public class ScheduleSalaryProfile extends SalaryProfile {

    @Column(name = "source_note", columnDefinition = "TEXT")
    private String sourceNote;

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("effectiveDate ASC")
    private List<SalaryProfilePoint> points = new ArrayList<>();

    @Override
    public String getProfileKind() {
        return "SCHEDULE";
    }
}
