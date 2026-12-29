package br.com.guilherme.javabase.report;

import java.util.List;
import java.util.Objects;

/**
 * Consulta montada pelo usuario (ou relatorio padrao): so' chaves do catalogo, operadores de lista fechada e
 * valores em texto. Listas ausentes viram vazias; quem confere o resto e' o {@link ReportDefinitionValidator}.
 */
public record ReportDefinition(String subject, List<Group> groupBy, List<Value> values, List<String> columns,
        List<Filter> filters, List<Sort> sort, Output output, DefaultPeriod defaultPeriod, List<Having> having) {

    public ReportDefinition {
        groupBy = copy(groupBy);
        values = copy(values);
        columns = copy(columns);
        filters = copy(filters);
        sort = copy(sort);
        having = copy(having);
    }

    /** Sem filtro pelo resultado. */
    public ReportDefinition(final String subject, final List<Group> groupBy, final List<Value> values,
            final List<String> columns, final List<Filter> filters, final List<Sort> sort, final Output output,
            final DefaultPeriod defaultPeriod) {
        this(subject, groupBy, values, columns, filters, sort, output, defaultPeriod, null);
    }

    public record Group(String field, Granularity granularity) {

        public Group(final String field) {
            this(field, null);
        }
    }

    /** {@code field} nulo so' com {@code COUNT}: conta os registros. */
    public record Value(Aggregation aggregation, String field) {

        /** Chave da coluna no resultado. */
        public String key() {
            return field == null ? String.valueOf(aggregation) : aggregation + ":" + field;
        }
    }

    public record Filter(String field, Operator operator, List<String> values, Boolean askOnRun) {

        public Filter {
            values = copy(values);
            // Ausente no JSON = false.
            askOnRun = Boolean.TRUE.equals(askOnRun);
        }
    }

    /** Filtro pelo resultado, depois de agrupar; {@code key} e' a {@link Value#key()} de um dos valores. */
    public record Having(String key, Operator operator, List<String> values, Boolean askOnRun) {

        public Having {
            values = copy(values);
            askOnRun = Boolean.TRUE.equals(askOnRun);
        }
    }

    public record Sort(String key, Direction direction) {
    }

    public enum Aggregation {
        COUNT, SUM, AVG, MIN, MAX
    }

    public enum Granularity {
        DAY, MONTH, YEAR
    }

    public enum Operator {
        EQ, NE, GT, GE, LT, LE, BETWEEN, IN, NOT_IN, CONTAINS, IS_NULL, NOT_NULL
    }

    public enum Output {
        TABLE, BAR, LINE, PIE, NUMBER
    }

    public enum DefaultPeriod {
        CURRENT_MONTH, LAST_30_DAYS, LAST_3_MONTHS, LAST_12_MONTHS, CURRENT_YEAR
    }

    public enum Direction {
        ASC, DESC
    }

    // Elemento nulo (JSON "[null]") e' descartado em vez de virar NullPointerException.
    private static <T> List<T> copy(final List<T> list) {
        return list == null ? List.of() : list.stream().filter(Objects::nonNull).toList();
    }
}
