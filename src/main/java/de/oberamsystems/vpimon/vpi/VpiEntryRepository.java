package de.oberamsystems.vpimon.vpi;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VpiEntryRepository extends JpaRepository<VpiEntry, UUID> {

    record AnnualVpiAggregate(String countryCode, int year, BigDecimal sumVpi, long monthCount) {
        AnnualVpiSummary toSummary() {
            return AnnualVpiSummary.fromSum(countryCode, year, sumVpi, monthCount);
        }
    }

    List<VpiEntry> findByCountryCode(String countryCode);

    Optional<VpiEntry> findByCountryCodeAndYearAndMonth(String countryCode, int year, short month);

    List<VpiEntry> findByCountryCodeAndYearOrderByMonthAsc(String countryCode, int year);

    Optional<VpiEntry> findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearDescMonthDesc(String countryCode);

    Optional<VpiEntry> findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearAscMonthAsc(String countryCode);

    @Query("""
            SELECT new de.oberamsystems.vpimon.vpi.VpiEntryRepository$AnnualVpiAggregate(
                e.countryCode, e.year, SUM(e.vpiValue), COUNT(e.vpiValue)
            )
            FROM VpiEntry e
            WHERE e.countryCode = :countryCode
              AND e.vpiValue IS NOT NULL
            GROUP BY e.countryCode, e.year
            ORDER BY e.year ASC
            """)
    List<AnnualVpiAggregate> findAnnualAggregates(@Param("countryCode") String countryCode);

    @Query("""
            SELECT new de.oberamsystems.vpimon.vpi.VpiEntryRepository$AnnualVpiAggregate(
                e.countryCode, e.year, SUM(e.vpiValue), COUNT(e.vpiValue)
            )
            FROM VpiEntry e
            WHERE e.countryCode = :countryCode
              AND e.year = :year
              AND e.vpiValue IS NOT NULL
            GROUP BY e.countryCode, e.year
            """)
    Optional<AnnualVpiAggregate> findAnnualAggregate(
            @Param("countryCode") String countryCode,
            @Param("year") int year);

    default List<AnnualVpiSummary> findAnnualSummaries(String countryCode) {
        return findAnnualAggregates(countryCode).stream()
                .map(AnnualVpiAggregate::toSummary)
                .toList();
    }

    default Optional<AnnualVpiSummary> findAnnualSummary(String countryCode, int year) {
        return findAnnualAggregate(countryCode, year)
                .map(AnnualVpiAggregate::toSummary);
    }
}
