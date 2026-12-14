package de.oberamsystems.vpimon.vpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.oberamsystems.vpimon.AbstractIntegrationTest;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;

class VpiImportServiceIT extends AbstractIntegrationTest {

    @Autowired
    private VpiEntryRepository repository;

    @Autowired
    private VpiImportService importService;

    @Test
    void startupSeederLoadsFullGermanDatasetWithNullPlaceholderAndMarkers() {
        List<VpiEntry> germanEntries = repository.findByCountryCode("DE");
        assertThat(germanEntries).hasSize(432);

        // 1991-01: vpi=60.50, bym="." -> NULL
        VpiEntry jan1991 = repository.findByCountryCodeAndYearAndMonth("DE", 1991, (short) 1).orElseThrow();
        assertThat(jan1991.getId()).isNotNull();
        assertThat(jan1991.getVpiValue()).isEqualByComparingTo("60.50");
        assertThat(jan1991.getMomChangePct()).isNull();
        assertThat(jan1991.getUpdatedAt()).isNotNull();

        // 1991-03: vpi=60.80, bym="-" -> 0.00
        VpiEntry mar1991 = repository.findByCountryCodeAndYearAndMonth("DE", 1991, (short) 3).orElseThrow();
        assertThat(mar1991.getVpiValue()).isEqualByComparingTo("60.80");
        assertThat(mar1991.getMomChangePct()).isEqualByComparingTo("0.00");

        // 2026-12: placeholder row with NULL vpi_value and NULL mom_change_pct
        VpiEntry dec2026 = repository.findByCountryCodeAndYearAndMonth("DE", 2026, (short) 12).orElseThrow();
        assertThat(dec2026.getVpiValue()).isNull();
        assertThat(dec2026.getMomChangePct()).isNull();

        // Latest published month ignores Dec 2026 NULL placeholder
        VpiEntry latestPublished = repository
                .findFirstByCountryCodeAndVpiValueIsNotNullOrderByYearDescMonthDesc("DE")
                .orElseThrow();
        assertThat(latestPublished.getYear()).isEqualTo(2026);
        assertThat(latestPublished.getMonth()).isEqualTo((short) 11);
        assertThat(latestPublished.getVpiValue()).isEqualByComparingTo("125.90");
    }

    @Test
    void reimportingBundledCsvIsStrictlyIdempotent() throws IOException {
        try (InputStream is = new ClassPathResource("data/vpi.csv").getInputStream()) {
            VpiImportResult result = importService.importCsv(is, "DE");

            assertThat(result.countryCode()).isEqualTo("DE");
            assertThat(result.inserted()).isZero();
            assertThat(result.updated()).isZero();
            assertThat(result.unchanged()).isEqualTo(432);
            assertThat(result.totalProcessed()).isEqualTo(432);
        }
        assertThat(repository.findByCountryCode("DE")).hasSize(432);
    }

    @Test
    void annualSummariesExcludeNullPlaceholdersAndReportMonthCount() {
        AnnualVpiSummary summary2020 = repository.findAnnualSummary("DE", 2020).orElseThrow();
        assertThat(summary2020.monthCount()).isEqualTo(12);
        assertThat(summary2020.isCompleteYear()).isTrue();
        assertThat(summary2020.averageVpi()).isBetween(new BigDecimal("99.9"), new BigDecimal("100.1"));

        AnnualVpiSummary summary2026 = repository.findAnnualSummary("DE", 2026).orElseThrow();
        assertThat(summary2026.monthCount()).isEqualTo(11);
        assertThat(summary2026.isCompleteYear()).isFalse();
        // Jan–Nov 2026 values are all between 122.8 and 126.6; NULL Dec 2026 must NOT drag average down
        assertThat(summary2026.averageVpi()).isBetween(new BigDecimal("124.5"), new BigDecimal("125.5"));

        List<AnnualVpiSummary> allSummaries = repository.findAnnualSummaries("DE");
        assertThat(allSummaries).hasSize(36);
        assertThat(allSummaries.getFirst().year()).isEqualTo(1991);
        assertThat(allSummaries.getLast().year()).isEqualTo(2026);
    }

    @Test
    void supportsMultipleCountriesAndUpdatesExistingPlaceholderInPlace() {
        String austriaCsv = """
                year,month,vpi,bym
                2026,November,"124,0","0,2"
                2026,Dezember,...,...
                """;
        VpiImportResult initialAt = importService.importCsv(
                new ByteArrayInputStream(austriaCsv.getBytes(StandardCharsets.UTF_8)), "AT");
        assertThat(initialAt.inserted()).isEqualTo(2);
        assertThat(initialAt.updated()).isZero();

        VpiEntry atDecPlaceholder = repository.findByCountryCodeAndYearAndMonth("AT", 2026, (short) 12).orElseThrow();
        assertThat(atDecPlaceholder.getVpiValue()).isNull();

        String austriaUpdateCsv = """
                year,month,vpi,bym
                2026,November,"124,0","0,2"
                2026,Dezember,"124,5","0,4"
                """;
        VpiImportResult updatedAt = importService.importCsv(
                new ByteArrayInputStream(austriaUpdateCsv.getBytes(StandardCharsets.UTF_8)), "AT");
        assertThat(updatedAt.inserted()).isZero();
        assertThat(updatedAt.updated()).isEqualTo(1);
        assertThat(updatedAt.unchanged()).isEqualTo(1);

        VpiEntry atDecPublished = repository.findByCountryCodeAndYearAndMonth("AT", 2026, (short) 12).orElseThrow();
        assertThat(atDecPublished.getId()).isEqualTo(atDecPlaceholder.getId());
        assertThat(atDecPublished.getVpiValue()).isEqualByComparingTo("124.50");
        assertThat(atDecPublished.getMomChangePct()).isEqualByComparingTo("0.40");

        // German dataset remains untouched
        assertThat(repository.findByCountryCode("DE")).hasSize(432);
    }

    @Test
    void rejectsInvalidCountryCode() {
        String csv = "year,month,vpi,bym\n2026,Januar,\"122,8\",\"0,1\"\n";
        assertThatThrownBy(() -> importService.importCsv(
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)), "deu"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid ISO 3166-1 alpha-2");
    }
}
