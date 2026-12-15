package de.oberamsystems.vpimon.history;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalaryEntryRepository extends JpaRepository<SalaryEntry, UUID> {

    List<SalaryEntry> findByUserIdOrderByEffectiveDateAscCreatedAtAsc(UUID userId);

    Optional<SalaryEntry> findByIdAndUserId(UUID id, UUID userId);
}
