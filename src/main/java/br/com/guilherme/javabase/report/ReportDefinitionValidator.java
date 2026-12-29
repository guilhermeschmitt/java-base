package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.Filter;
import br.com.guilherme.javabase.report.ReportDefinition.Group;
import br.com.guilherme.javabase.report.ReportDefinition.Having;
import br.com.guilherme.javabase.report.ReportDefinition.Operator;
import br.com.guilherme.javabase.report.ReportDefinition.Output;
import br.com.guilherme.javabase.report.ReportDefinition.Value;

/** Confere uma definicao contra o catalogo. Puro: nao le banco nem usuario logado. */
public final class ReportDefinitionValidator {

    private static final int MAX_GROUPS = 2;
    private static final int MAX_VALUES = 10;
    private static final int MAX_COLUMNS = 30;
    private static final int MAX_FILTERS = 20;
    private static final int MAX_LIST = 1000;
    private static final int MAX_HAVING = 10;

    private ReportDefinitionValidator() {
    }

    /** 400 com os motivos; {@code run} exige tambem os valores dos filtros "perguntar ao executar". */
    public static void validate(final ReportCatalog catalog, final ReportDefinition definition, final boolean run) {
        final List<String> errors = errors(catalog, definition, run);
        if (!errors.isEmpty())
            throw invalid(String.join("; ", errors));
    }

    static BadRequestException invalid(final String detail) {
        return new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_REPORT, detail);
    }

    static List<String> errors(final ReportCatalog catalog, final ReportDefinition definition, final boolean run) {
        if (definition == null)
            return List.of("definition is required");
        final ReportSubject subject = catalog.subject(definition.subject());
        if (subject == null)
            return List.of("unknown subject " + definition.subject());

        final List<String> errors = new ArrayList<>();
        final Set<String> keys = new LinkedHashSet<>();
        if (definition.output() == null)
            errors.add("output is required");
        if (definition.values().isEmpty() == definition.columns().isEmpty())
            errors.add("inform either values or columns");
        if (!definition.columns().isEmpty() && (definition.output() != Output.TABLE || !definition.groupBy().isEmpty()))
            errors.add("columns are only for a TABLE without grouping");
        if (definition.output() == Output.NUMBER && (definition.values().size() != 1 || !definition.groupBy().isEmpty()))
            errors.add("NUMBER takes one value and no grouping");
        if (definition.groupBy().size() > MAX_GROUPS)
            errors.add("at most " + MAX_GROUPS + " groupings");
        if (definition.values().size() > MAX_VALUES || definition.columns().size() > MAX_COLUMNS
                || definition.filters().size() > MAX_FILTERS)
            errors.add("too many values, columns or filters");

        for (final Group group : definition.groupBy()) {
            final ReportField field = subject.field(group.field());
            if (field == null || !field.canGroup())
                errors.add("field cannot be grouped: " + group.field());
            else if (group.granularity() != null && !field.type().isDate())
                errors.add("granularity only applies to dates: " + group.field());
            if (!keys.add(group.field()))
                errors.add("repeated column: " + group.field());
        }
        for (final Value value : definition.values()) {
            if (value.aggregation() == null) {
                errors.add("aggregation is required");
                continue;
            }
            if (value.field() == null) {
                if (value.aggregation() != Aggregation.COUNT)
                    errors.add(value.aggregation() + " needs a field");
            } else {
                final ReportField field = subject.field(value.field());
                if (field == null || !field.aggregations().contains(value.aggregation()))
                    errors.add("aggregation not allowed: " + value.key());
            }
            if (!keys.add(value.key()))
                errors.add("repeated column: " + value.key());
        }
        for (final String column : definition.columns()) {
            if (subject.field(column) == null)
                errors.add("unknown field: " + column);
            if (!keys.add(column))
                errors.add("repeated column: " + column);
        }
        for (final Filter filter : definition.filters())
            checkFilter(subject, filter, run, errors);
        if (!definition.having().isEmpty() && definition.groupBy().isEmpty())
            errors.add("result filters need grouping");
        if (definition.having().size() > MAX_HAVING)
            errors.add("at most " + MAX_HAVING + " result filters");
        for (final Having having : definition.having())
            checkHaving(subject, definition.values(), having, run, errors);

        final Set<String> sorted = new HashSet<>();
        definition.sort().forEach(sort -> {
            if (!keys.contains(sort.key()) || !sorted.add(sort.key()))
                errors.add("cannot sort by: " + sort.key());
        });
        return errors;
    }

    /**
     * Chaves que a definicao usa e o catalogo nao oferece mais (campo removido ou que deixou de agrupar, somar ou
     * filtrar). Assunto removido: a propria chave do assunto.
     */
    public static List<String> invalidFields(final ReportCatalog catalog, final ReportDefinition definition) {
        final ReportSubject subject = catalog.subject(definition.subject());
        if (subject == null)
            return definition.subject() == null ? List.of() : List.of(definition.subject());

        final Set<String> invalid = new LinkedHashSet<>();
        definition.groupBy().forEach(group -> {
            final ReportField field = subject.field(group.field());
            if (field == null || !field.canGroup())
                invalid.add(group.field());
        });
        definition.values().forEach(value -> {
            if (value.field() == null)
                return;
            final ReportField field = subject.field(value.field());
            if (field == null || !field.aggregations().contains(value.aggregation()))
                invalid.add(value.field());
        });
        definition.columns().stream().filter(column -> subject.field(column) == null).forEach(invalid::add);
        definition.filters().forEach(filter -> {
            final ReportField field = subject.field(filter.field());
            if (field == null || !field.canFilter())
                invalid.add(filter.field());
        });
        invalid.remove(null);
        return List.copyOf(invalid);
    }

    private static void checkFilter(final ReportSubject subject, final Filter filter, final boolean run,
            final List<String> errors) {
        final ReportField field = subject.field(filter.field());
        if (field == null || !field.canFilter()) {
            errors.add("field cannot be filtered: " + filter.field());
            return;
        }
        final Operator operator = filter.operator();
        if (operator == null || !allowed(field.type(), operator)) {
            errors.add("operator not allowed for " + field.key() + ": " + operator);
            return;
        }
        if (operator == Operator.IS_NULL || operator == Operator.NOT_NULL)
            return;
        checkValues(field, field.key(), operator, filter.values(), filter.askOnRun(), run, errors);
    }

    private static void checkHaving(final ReportSubject subject, final List<Value> values, final Having having,
            final boolean run, final List<String> errors) {
        final Value value = values.stream().filter(v -> v.key().equals(having.key())).findFirst().orElse(null);
        if (value == null) {
            errors.add("unknown result filter: " + having.key());
            return;
        }
        final Operator operator = having.operator();
        if (operator == null || !comparison(operator)) {
            errors.add("operator not allowed for " + having.key() + ": " + operator);
            return;
        }
        final ReportField field = ReportValues.resultField(subject, value);
        // Sem campo, o proprio valor ja' foi recusado.
        if (field != null)
            checkValues(field, value.key(), operator, having.values(), having.askOnRun(), run, errors);
    }

    private static void checkValues(final ReportField field, final String key, final Operator operator,
            final List<String> values, final boolean askOnRun, final boolean run, final List<String> errors) {
        // Salvo sem valor, a perguntar na hora.
        if (values.isEmpty() && askOnRun && !run)
            return;

        final int size = values.size();
        final boolean count = switch (operator) {
        case BETWEEN -> size == 2;
        case IN, NOT_IN -> size >= 1 && size <= MAX_LIST;
        default -> size == 1;
        };
        if (!count) {
            errors.add("wrong number of values for " + key);
            return;
        }
        for (final String text : values) {
            try {
                ReportValues.parse(field, text);
            } catch (final IllegalArgumentException e) {
                errors.add("invalid value for " + key);
                return;
            }
        }
    }

    /** Os operadores que comparam um resultado agregado. */
    private static boolean comparison(final Operator operator) {
        return switch (operator) {
        case EQ, NE, GT, GE, LT, LE, BETWEEN -> true;
        case IN, NOT_IN, CONTAINS, IS_NULL, NOT_NULL -> false;
        };
    }

    private static boolean allowed(final ReportFieldType type, final Operator operator) {
        return switch (operator) {
        case EQ, NE, IN, NOT_IN, IS_NULL, NOT_NULL -> true;
        case GT, GE, LT, LE, BETWEEN -> type == ReportFieldType.NUMBER || type.isDate();
        case CONTAINS -> type == ReportFieldType.TEXT;
        };
    }
}
