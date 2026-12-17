package de.oberamsystems.vpimon.tariff;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TariffEntryRepository extends JpaRepository<TariffEntry, UUID> {

    List<TariffEntry> findByTableIdOrderBySortOrderAscPayGroupAsc(UUID tableId);

    Optional<TariffEntry> findByTableIdAndPayGroup(UUID tableId, String payGroup);

    Optional<TariffEntry> findByIdAndTableId(UUID id, UUID tableId);
}
