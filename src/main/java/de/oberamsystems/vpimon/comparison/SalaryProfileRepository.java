package de.oberamsystems.vpimon.comparison;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SalaryProfileRepository extends JpaRepository<SalaryProfile, UUID> {

    List<SalaryProfile> findByScopeOrderByNameAsc(ProfileScope scope);

    List<SalaryProfile> findByScopeAndUserIdOrderByNameAscCreatedAtAsc(ProfileScope scope, UUID userId);

    Optional<SalaryProfile> findByIdAndScopeAndUserId(UUID id, ProfileScope scope, UUID userId);

    Optional<SalaryProfile> findByCode(String code);

    @Query("""
            SELECT p
            FROM SalaryProfile p
            WHERE p.id = :id
              AND (p.scope = de.oberamsystems.vpimon.comparison.ProfileScope.SYSTEM_WIDE
                   OR p.user.id = :userId)
            """)
    Optional<SalaryProfile> findVisibleByIdForUser(@Param("id") UUID id, @Param("userId") UUID userId);
}
