package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;

/**
 * Campo de um assunto. {@code expression} e' um trecho SQL fixo, escrito no codigo do projeto (coluna, calculo ou
 * subconsulta) - nunca vem do usuario. Os modificadores devolvem uma copia; campo nasce so' para listagem.
 *
 * @param withZone coluna com fuso ({@code TIMESTAMPTZ}): convertida para o fuso da aplicacao.
 */
public record ReportField(String key, String label, ReportFieldType type, String expression, boolean canGroup,
        boolean canFilter, Set<Aggregation> aggregations, List<Option> options, ReportUnit unit, boolean withZone) {

    public record Option(String value, String label) {
    }

    public ReportField {
        aggregations = Set.copyOf(aggregations);
        options = List.copyOf(options);
        for (final Aggregation aggregation : aggregations) {
            final boolean allowed = switch (aggregation) {
            case COUNT -> true;
            case SUM, AVG -> type == ReportFieldType.NUMBER;
            case MIN, MAX -> type == ReportFieldType.NUMBER || type.isDate();
            };
            if (!allowed)
                throw new IllegalStateException("Aggregation " + aggregation + " does not apply to " + key);
        }
        if (withZone && type != ReportFieldType.DATE && type != ReportFieldType.DATETIME)
            throw new IllegalStateException("Only date fields have a time zone: " + key);
        if (unit != null && type != ReportFieldType.NUMBER)
            throw new IllegalStateException("Only number fields have a unit: " + key);
    }

    public static ReportField text(final String key, final String label, final String expression) {
        return of(key, label, ReportFieldType.TEXT, expression);
    }

    public static ReportField number(final String key, final String label, final String expression) {
        return of(key, label, ReportFieldType.NUMBER, expression);
    }

    public static ReportField date(final String key, final String label, final String expression) {
        return of(key, label, ReportFieldType.DATE, expression);
    }

    public static ReportField dateTime(final String key, final String label, final String expression) {
        return of(key, label, ReportFieldType.DATETIME, expression);
    }

    public static ReportField bool(final String key, final String label, final String expression) {
        return of(key, label, ReportFieldType.BOOLEAN, expression);
    }

    /** Declare os valores aceitos com {@link #option} ou {@link #options}. */
    public static ReportField enumeration(final String key, final String label, final String expression) {
        return of(key, label, ReportFieldType.ENUM, expression);
    }

    private static ReportField of(final String key, final String label, final ReportFieldType type,
            final String expression) {
        return new ReportField(key, label, type, expression, false, false, Set.of(), List.of(), null, false);
    }

    public ReportField groupable() {
        return new ReportField(key, label, type, expression, true, canFilter, aggregations, options, unit, withZone);
    }

    public ReportField filterable() {
        return new ReportField(key, label, type, expression, canGroup, true, aggregations, options, unit, withZone);
    }

    public ReportField aggregations(final Aggregation... allowed) {
        return new ReportField(key, label, type, expression, canGroup, canFilter, Set.copyOf(Arrays.asList(allowed)),
                options, unit, withZone);
    }

    public ReportField unit(final ReportUnit newUnit) {
        return new ReportField(key, label, type, expression, canGroup, canFilter, aggregations, options, newUnit,
                withZone);
    }

    public ReportField zoned() {
        return new ReportField(key, label, type, expression, canGroup, canFilter, aggregations, options, unit, true);
    }

    public ReportField option(final String value, final String optionLabel) {
        final List<Option> all = new ArrayList<>(options);
        all.add(new Option(value, optionLabel));
        return new ReportField(key, label, type, expression, canGroup, canFilter, aggregations, all, unit, withZone);
    }

    /** Uma opcao por constante do enum, com o rotulo {@code IN_PROGRESS -> "In progress"}. */
    public ReportField options(final Class<? extends Enum<?>> enumType) {
        ReportField field = this;
        for (final Enum<?> constant : enumType.getEnumConstants()) {
            final String words = constant.name().replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
            field = field.option(constant.name(),
                    Character.toUpperCase(words.charAt(0)) + words.substring(1));
        }
        return field;
    }
}
