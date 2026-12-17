package de.oberamsystems.vpimon.tariff;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TariffTableRepository extends JpaRepository<TariffTable, UUID> {

    Optional<TariffTable> findByTableCode(String tableCode);

    List<TariffTable> findAllByOrderByNameAsc();
}
