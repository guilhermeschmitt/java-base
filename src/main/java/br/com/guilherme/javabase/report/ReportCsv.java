package br.com.guilherme.javabase.report;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * CSV do resultado (separador virgula, UTF-8 com BOM para o Excel). Texto que comeca como formula
 * ({@code = + - @}, tab ou CR) ganha um apostrofo; numeros saem como sao. Enum sai com o rotulo.
 */
final class ReportCsv {

    private ReportCsv() {
    }

    static String write(final ReportSubject subject, final ReportDtos.Result result) {
        final StringBuilder csv = new StringBuilder("\uFEFF");
        line(csv, result.columns().stream().map(column -> text(column.label())).toList());
        for (final List<Object> row : result.rows()) {
            final List<String> cells = new ArrayList<>(row.size());
            for (int i = 0; i < row.size(); i++)
                cells.add(cell(subject, result.columns().get(i), row.get(i)));
            line(csv, cells);
        }
        return csv.toString();
    }

    private static String cell(final ReportSubject subject, final ReportDtos.Column column, final Object value) {
        if (value == null)
            return "";
        if (value instanceof final BigDecimal decimal)
            return decimal.toPlainString();
        if (value instanceof Number || value instanceof Boolean)
            return value.toString();
        String text = value.toString();
        if (column.type() == ReportFieldType.ENUM)
            text = subject.field(column.key()).options().stream()
                    .filter(option -> option.value().equals(value.toString())).map(ReportField.Option::label)
                    .findFirst().orElse(text);
        return text(text);
    }

    private static String text(final String value) {
        final boolean formula = !value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0;
        final String safe = formula ? "'" + value : value;
        if (formula || safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r"))
            return '"' + safe.replace("\"", "\"\"") + '"';
        return safe;
    }

    private static void line(final StringBuilder csv, final List<String> cells) {
        csv.append(String.join(",", cells)).append("\r\n");
    }
}
