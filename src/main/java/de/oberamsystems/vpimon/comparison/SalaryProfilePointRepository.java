package de.oberamsystems.vpimon.comparison;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalaryProfilePointRepository extends JpaRepository<SalaryProfilePoint, UUID> {

    List<SalaryProfilePoint> findByProfileIdOrderByEffectiveDateAsc(UUID profileId);
}
