package de.oberamsystems.vpimon.vpi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class VpiCsvParserTest {

    private final VpiCsvParser parser = new VpiCsvParser();

    @Test
    void parsesGermanMonthsDecimalsAndDestatisMarkers() {
        String csv = """
                year,month,vpi,bym
                1991,Januar,"60,5",.
                1991,Februar,"60,8","0,5"
                1991,März,"60,8",-
                1993,September,"68,2","-0,1"
                2026,Dezember,...,...
                """;

        List<VpiCsvRow> rows = parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(rows).hasSize(5);

        assertThat(rows.get(0)).isEqualTo(new VpiCsvRow(1991, (short) 1, new BigDecimal("60.5"), null));
        assertThat(rows.get(1)).isEqualTo(new VpiCsvRow(1991, (short) 2, new BigDecimal("60.8"), new BigDecimal("0.5")));
        assertThat(rows.get(2)).isEqualTo(new VpiCsvRow(1991, (short) 3, new BigDecimal("60.8"), new BigDecimal("0.0")));
        assertThat(rows.get(3)).isEqualTo(new VpiCsvRow(1993, (short) 9, new BigDecimal("68.2"), new BigDecimal("-0.1")));
        assertThat(rows.get(4)).isEqualTo(new VpiCsvRow(2026, (short) 12, null, null));
    }

    @Test
    void rejectsInvalidHeader() {
        String csv = "wrong,header,vpi,bym\n1991,Januar,\"60,5\",.\n";

        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(VpiCsvParseException.class)
                .hasMessageContaining("Invalid CSV header");
    }

    @Test
    void rejectsUnknownMonth() {
        String csv = "year,month,vpi,bym\n1991,January,\"60,5\",.\n";

        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(VpiCsvParseException.class)
                .hasMessageContaining("unknown German month");
    }

    @Test
    void rejectsInvalidDecimal() {
        String csv = "year,month,vpi,bym\n1991,Januar,\"abc\",.\n";

        assertThatThrownBy(() -> parser.parse(new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(VpiCsvParseException.class)
                .hasMessageContaining("invalid decimal");
    }
}
