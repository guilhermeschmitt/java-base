package br.com.guilherme.javabase.report;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.Direction;
import br.com.guilherme.javabase.report.ReportDefinition.Filter;
import br.com.guilherme.javabase.report.ReportDefinition.Granularity;
import br.com.guilherme.javabase.report.ReportDefinition.Group;
import br.com.guilherme.javabase.report.ReportDefinition.Having;
import br.com.guilherme.javabase.report.ReportDefinition.Operator;
import br.com.guilherme.javabase.report.ReportDefinition.Sort;
import br.com.guilherme.javabase.report.ReportDefinition.Value;

/**
 * Monta o SQL de uma definicao ja' validada, so' com trechos do catalogo; tudo o que veio do usuario vai como
 * parametro. Puro: quem pede, a hora e o fuso chegam por parametro. GROUP BY e ORDER BY usam a posicao da coluna,
 * porque um trecho com parametro repetido nao seria reconhecido como a mesma expressao.
 */
final class ReportSqlBuilder {

    private final ReportSubject subject;
    private final Map<String, Object> params = new HashMap<>();

    private ReportSqlBuilder(final ReportSubject subject) {
        this.subject = subject;
    }

    static ReportSql build(final ReportSubject subject, final ReportDefinition definition, final LocalDate from,
            final LocalDate to, final ReportUser user, final LocalDateTime now, final ZoneId zone, final int limit) {
        final ReportSqlBuilder builder = new ReportSqlBuilder(subject);
        final Map<String, Object> params = builder.params;
        params.put("clientId", user.clientId());
        params.put("userId", user.userId());
        params.put("departmentId", user.departmentId() == null ? -1L : user.departmentId());
        // Lista vazia vira "IN ()", que o banco recusa.
        params.put("managedDepartmentIds",
                user.managedDepartmentIds().isEmpty() ? List.of(-1L) : user.managedDepartmentIds());
        params.put("today", now.toLocalDate());
        params.put("now", now);
        params.put("zone", zone.getId());
        params.put("periodFrom", from);
        params.put("periodTo", to);
        params.put("limit", limit);
        return builder.build(definition, user);
    }

    private ReportSql build(final ReportDefinition definition, final ReportUser user) {
        final List<String> select = new ArrayList<>();
        final List<ReportDtos.Column> columns = new ArrayList<>();
        for (final Group group : definition.groupBy())
            addGroup(group, select, columns);
        for (final Value value : definition.values())
            addValue(value, select, columns);
        for (final String key : definition.columns())
            addDetail(subject.field(key), select, columns);
        // Depois das colunas visiveis; o id entra no GROUP BY, e o complemento e' um por id.
        final List<ReportSql.Identity> identities = new ArrayList<>();
        final List<Integer> grouped = new ArrayList<>();
        for (int i = 1; i <= definition.groupBy().size(); i++)
            grouped.add(i);
        for (int i = 0; i < definition.groupBy().size(); i++) {
            final ReportField field = subject.field(definition.groupBy().get(i).field());
            if (field.groupKey() == null)
                continue;
            select.add("(" + field.groupKey() + ")");
            final int key = select.size() - 1;
            grouped.add(select.size());
            int hint = -1;
            if (field.groupHint() != null) {
                select.add("MIN(CAST((" + field.groupHint() + ") AS text))");
                hint = select.size() - 1;
            }
            identities.add(new ReportSql.Identity(i, key, hint));
        }

        final List<String> where = new ArrayList<>();
        where.add(subject.where());
        where.add("(" + subject.visibility(user) + ")");
        where.add("CAST(" + expression(subject.period()) + " AS date) BETWEEN :periodFrom AND :periodTo");
        for (final Filter filter : definition.filters())
            where.add(condition(subject.field(filter.field()), filter));

        final StringBuilder sql = new StringBuilder("SELECT ").append(String.join(", ", select))
                .append(" FROM ").append(subject.from()).append(" WHERE ").append(String.join(" AND ", where));

        if (!definition.groupBy().isEmpty())
            sql.append(" GROUP BY ")
                    .append(String.join(", ", grouped.stream().map(String::valueOf).toList()));
        if (!definition.having().isEmpty())
            sql.append(" HAVING ").append(String.join(" AND ",
                    definition.having().stream().map(having -> condition(definition.values(), having)).toList()));

        final List<String> order = new ArrayList<>();
        for (final Sort sort : definition.sort()) {
            for (int i = 0; i < columns.size(); i++)
                if (columns.get(i).key().equals(sort.key()))
                    order.add((i + 1) + (sort.direction() == Direction.DESC ? " DESC" : " ASC") + " NULLS LAST");
        }
        // Desempate, para a ordem (e o corte no limite) ser sempre a mesma.
        if (!definition.columns().isEmpty()) {
            if (order.isEmpty())
                order.add(expression(subject.period()) + " DESC");
            order.add(subject.alias() + ".id");
        } else {
            for (final int position : grouped)
                order.add(position + " ASC NULLS LAST");
        }
        if (!order.isEmpty())
            sql.append(" ORDER BY ").append(String.join(", ", order));
        sql.append(" LIMIT :limit");
        return new ReportSql(sql.toString(), params, columns, identities);
    }

    private void addGroup(final Group group, final List<String> select, final List<ReportDtos.Column> columns) {
        final ReportField field = subject.field(group.field());
        String sql = expression(field);
        Granularity granularity = null;
        if (field.type().isDate()) {
            granularity = group.granularity() == null ? Granularity.DAY : group.granularity();
            sql = "to_char(" + sql + ", '" + switch (granularity) {
            case DAY -> "YYYY-MM-DD";
            case MONTH -> "YYYY-MM";
            case YEAR -> "YYYY";
            } + "')";
        }
        select.add(sql);
        columns.add(new ReportDtos.Column(field.key(), field.label(), field.type(), ReportDtos.Role.GROUP,
                granularity, field.unit()));
    }

    private void addValue(final Value value, final List<String> select, final List<ReportDtos.Column> columns) {
        if (value.field() == null) {
            select.add(aggregate(value));
            columns.add(new ReportDtos.Column(value.key(), "Count", ReportFieldType.NUMBER, ReportDtos.Role.VALUE,
                    null, null));
            return;
        }
        final ReportField field = subject.field(value.field());
        final Aggregation aggregation = value.aggregation();
        ReportFieldType type = ReportFieldType.NUMBER;
        if (aggregation == Aggregation.MIN || aggregation == Aggregation.MAX) {
            type = field.type();
            select.add(formatted(field, aggregate(value)));
        } else
            select.add(aggregate(value));
        final String prefix = switch (aggregation) {
        case COUNT -> "Count of ";
        case SUM -> "Sum of ";
        case AVG -> "Average of ";
        case MIN -> "Minimum of ";
        case MAX -> "Maximum of ";
        };
        columns.add(new ReportDtos.Column(value.key(), prefix + field.label(), type, ReportDtos.Role.VALUE, null,
                aggregation == Aggregation.COUNT ? null : field.unit()));
    }

    // A mesma expressao no SELECT e no HAVING, para o filtro comparar o que aparece no resultado.
    private String aggregate(final Value value) {
        if (value.field() == null)
            return "COUNT(*)";
        final String sql = value.aggregation() + "(" + expression(subject.field(value.field())) + ")";
        return switch (value.aggregation()) {
        case SUM, AVG -> "ROUND(CAST(" + sql + " AS numeric), 2)";
        case COUNT, MIN, MAX -> sql;
        };
    }

    private void addDetail(final ReportField field, final List<String> select, final List<ReportDtos.Column> columns) {
        select.add(formatted(field, expression(field)));
        columns.add(new ReportDtos.Column(field.key(), field.label(), field.type(), ReportDtos.Role.DETAIL, null,
                field.unit()));
    }

    // Datas saem como texto ISO, sem depender do fuso de quem serializa.
    private static String formatted(final ReportField field, final String sql) {
        return switch (field.type()) {
        case DATE -> "to_char(" + sql + ", 'YYYY-MM-DD')";
        case DATETIME -> "to_char(" + sql + ", 'YYYY-MM-DD\"T\"HH24:MI:SS')";
        default -> sql;
        };
    }

    private static String expression(final ReportField field) {
        final String sql = "(" + field.expression() + ")";
        return field.withZone() ? "(" + sql + " AT TIME ZONE :zone)" : sql;
    }

    private String condition(final List<Value> values, final Having having) {
        final Value value = values.stream().filter(v -> v.key().equals(having.key())).findFirst().orElseThrow();
        final ReportField field = ReportValues.resultField(subject, value);
        final String sql = aggregate(value);
        final List<String> texts = having.values();
        final Operator operator = having.operator();
        return switch (operator) {
        case EQ, GT, GE, LT, LE -> compare(field, sql, symbol(operator), texts.get(0));
        // Grupo sem valor tambem e' "diferente".
        case NE -> "(" + sql + " IS NULL OR " + compare(field, sql, symbol(operator), texts.get(0)) + ")";
        case BETWEEN -> "(" + compare(field, sql, ">=", texts.get(0)) + " AND "
                + compare(field, sql, "<=", texts.get(1)) + ")";
        case IN, NOT_IN, CONTAINS, IS_NULL, NOT_NULL ->
            throw new IllegalStateException("Operator not allowed in a result filter: " + operator);
        };
    }

    private static String symbol(final Operator operator) {
        return switch (operator) {
        case EQ -> "=";
        case NE -> "<>";
        case GT -> ">";
        case GE -> ">=";
        case LT -> "<";
        case LE -> "<=";
        default -> throw new IllegalStateException("Not a comparison: " + operator);
        };
    }

    // O resultado mostra a data sem hora e a data e hora sem fracao de segundo: compara-se o mesmo.
    private String compare(final ReportField field, final String sql, final String operator, final String text) {
        final Object value = ReportValues.parse(field, text);
        final String shown = switch (field.type()) {
        case DATE -> "CAST(" + sql + " AS date)";
        case DATETIME -> value instanceof LocalDate ? "CAST(" + sql + " AS date)" : "date_trunc('second', " + sql + ")";
        default -> sql;
        };
        return shown + " " + operator + " " + param(value);
    }

    private String condition(final ReportField field, final Filter filter) {
        final String sql = expression(field);
        final List<String> values = filter.values();
        return switch (filter.operator()) {
        case IS_NULL -> sql + " IS NULL";
        case NOT_NULL -> sql + " IS NOT NULL";
        case EQ -> compare(field, "=", values.get(0));
        // Sem valor tambem e' "diferente".
        case NE -> "(" + sql + " IS NULL OR " + compare(field, "<>", values.get(0)) + ")";
        case GT -> compare(field, ">", values.get(0));
        case GE -> compare(field, ">=", values.get(0));
        case LT -> compare(field, "<", values.get(0));
        case LE -> compare(field, "<=", values.get(0));
        case BETWEEN -> "(" + compare(field, ">=", values.get(0)) + " AND " + compare(field, "<=", values.get(1)) + ")";
        case IN -> any(field, values);
        case NOT_IN -> "(" + sql + " IS NULL OR NOT " + any(field, values) + ")";
        case CONTAINS -> "strpos(lower(CAST(" + sql + " AS text)), lower(CAST("
                + param(ReportValues.parse(field, values.get(0))) + " AS text))) > 0";
        };
    }

    private String any(final ReportField field, final List<String> values) {
        return "(" + String.join(" OR ", values.stream().map(value -> compare(field, "=", value)).toList()) + ")";
    }

    private String compare(final ReportField field, final String operator, final String text) {
        final Object value = ReportValues.parse(field, text);
        String sql = expression(field);
        // Valor sem hora num campo data e hora vale o dia inteiro.
        if (field.type() == ReportFieldType.DATETIME && value instanceof LocalDate)
            sql = "CAST(" + sql + " AS date)";
        return sql + " " + operator + " " + param(value);
    }

    private String param(final Object value) {
        final String name = "p" + params.size();
        params.put(name, value);
        return ":" + name;
    }
}
