package br.com.guilherme.javabase.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ReportLabelsTest {

    // Nome, contagem, id e complemento: o SELECT de um agrupamento com complemento.
    private static final ReportSql QUERY = new ReportSql("", Map.of(), List.of(column("name"), column("count")),
            List.of(new ReportSql.Identity(0, 2, 3)));

    private static ReportDtos.Column column(final String key) {
        return new ReportDtos.Column(key, key, ReportFieldType.TEXT, ReportDtos.Role.GROUP, null, null);
    }

    private static List<Object> row(final Object... values) {
        return Arrays.asList(values);
    }

    private static List<Object> names(final List<Object>... rows) {
        return ReportLabels.distinguish(List.of(rows), QUERY).stream().map(values -> values.get(0)).toList();
    }

    @Test
    void sameTextOfDifferentRecordsGetsTheHint() {
        assertThat(ReportLabels.distinguish(List.of(row("Ana", 1, 7L, "ana@x"), row("Ana", 2, 8L, "ana.s@x"),
                row("Bia", 3, 9L, "bia@x")), QUERY))
                .containsExactly(row("Ana (ana@x)", 1), row("Ana (ana.s@x)", 2), row("Bia", 3));
    }

    @Test
    void sameRecordInSeveralRowsKeepsTheText() {
        assertThat(names(row("Ana", 1, 7L, "ana@x"), row("Ana", 2, 7L, "ana@x"))).containsExactly("Ana", "Ana");
    }

    @Test
    void missingOrRepeatedHintFallsBackToTheId() {
        assertThat(names(row("Ana", 1, 7L, null), row("Ana", 1, 8L, "a@x"), row("Ana", 1, 9L, "a@x")))
                .containsExactly("Ana (#7)", "Ana (#8)", "Ana (#9)");
    }

    @Test
    void emptyTextIsLeftAlone() {
        assertThat(names(row(null, 1, null, null))).containsExactly((Object) null);
    }
}
