package de.oberamsystems.vpimon.tariff;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TariffStepRepository extends JpaRepository<TariffStep, UUID> {

    List<TariffStep> findByEntryIdOrderBySortOrderAscEffectiveDateAsc(UUID entryId);

    List<TariffStep> findByEntryIdAndStepOrderByEffectiveDateAsc(UUID entryId, String step);

    Optional<TariffStep> findByEntryIdAndStepAndEffectiveDate(UUID entryId, String step, LocalDate effectiveDate);
}
