package br.com.guilherme.javabase.criteria;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.List;

import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.BooleanPath;
import com.querydsl.core.types.dsl.DatePath;
import com.querydsl.core.types.dsl.EnumPath;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.core.types.dsl.TemporalExpression;
import com.querydsl.core.types.dsl.TimePath;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;

public class ProcessFilter {
    ProcessFilter() {
    }

    public static BooleanExpression date(final DatePath<? super Comparable<?>> expression, final SearchOperation type,
            final List<String> list) {
        LocalDate value = null;

        if (!isNull(list.get(0)))
            value = LocalDate.parse(list.get(0));

        switch (type) {
            case GREATER_THAN_OR_EQUAL:
                return expression.goe(value);
            case GREATER_THAN:
                return expression.gt(value);
            case LESS_THAN_OR_EQUAL:
                return expression.loe(value);
            case LESS_THAN:
                return expression.lt(value);
            case NOT_EQUAL:
                if (value == null)
                    return expression.isNotNull();
                else
                    return expression.ne(value);
            case EQUAL:
                if (value == null)
                    return expression.isNull();
                else
                    return expression.eq(value);
            case BETWEEN:
                final LocalDate value2 = LocalDate.parse(list.get(1));
                return expression.between(value, value2);
            case IN:
                return expression.in(getDates(list));
            case NOT_IN:
                return expression.notIn(getDates(list));
            default:
                return null;
        }
    }

    public static BooleanExpression time(final TimePath<? super Comparable<?>> expression, final SearchOperation type,
            final List<String> list) {
        LocalTime value = null;

        if (!isNull(list.get(0)))
            value = LocalTime.parse(list.get(0));

        switch (type) {
            case GREATER_THAN_OR_EQUAL:
                return expression.goe(value);
            case GREATER_THAN:
                return expression.gt(value);
            case LESS_THAN_OR_EQUAL:
                return expression.loe(value);
            case LESS_THAN:
                return expression.lt(value);
            case NOT_EQUAL:
                if (value == null)
                    return expression.isNotNull();
                else
                    return expression.ne(value);
            case EQUAL:
                if (value == null)
                    return expression.isNull();
                else
                    return expression.eq(value);
            case BETWEEN:
                final LocalTime value2 = LocalTime.parse(list.get(1));
                return expression.between(value, value2);
            case IN:
                return expression.in(getTimes(list));
            case NOT_IN:
                return expression.notIn(getTimes(list));
            default:
                return null;
        }
    }

    public static BooleanExpression string(final StringPath expression, final SearchOperation type,
            final List<String> values) {
        final String value = values.get(0);

        switch (type) {
            case CONTAINS:
                return expression.containsIgnoreCase(value);
            case EQUAL:
                return expression.equalsIgnoreCase(value);
            case NOT_EQUAL:
                return expression.notEqualsIgnoreCase(value);
            case IN:
                return expression.in(values);
            case NOT_IN:
                return expression.notIn(values);
            case LIKE:
                return expression.likeIgnoreCase(value);
            case STARTS_WITH:
                return expression.startsWithIgnoreCase(value);
            case ENDS_WITH:
                return expression.endsWithIgnoreCase(value);
            case GREATER_THAN_OR_EQUAL:
                return expression.goe(value);
            case GREATER_THAN:
                return expression.gt(value);
            case LESS_THAN_OR_EQUAL:
                return expression.loe(value);
            case LESS_THAN:
                return expression.lt(value);
            default:
                return null;
        }
    }

    @SuppressWarnings("unchecked")
    protected static BooleanExpression number(final NumberExpression expression, final SearchOperation type,
            final List<String> list) {
        Number value = null;

        if (!isNull(list.get(0)))
            value = getValue(expression, list, 0);

        switch (type) {
            case GREATER_THAN_OR_EQUAL:
                return expression.goe(value);
            case GREATER_THAN:
                return expression.gt(value);
            case LESS_THAN_OR_EQUAL:
                return expression.loe(value);
            case LESS_THAN:
                return expression.lt(value);
            case NOT_EQUAL:
                if (value == null)
                    return expression.isNotNull();
                else
                    return expression.ne(value);
            case EQUAL:
                if (value == null)
                    return expression.isNull();
                else
                    return expression.eq(value);
            case BETWEEN:
                Number value2 = null;
                if (list.size() == 2)
                    value2 = getValue(expression, list, 1);
                return expression.between(value, value2);
            case IN:
                return expression.in(getValues(expression, list));
            case NOT_IN:
                return expression.notIn(getValues(expression, list));
            default:
                return null;
        }
    }

    protected static BooleanExpression bool(final BooleanPath expression, final SearchOperation type,
            final List<String> list) {

        final String value = list.get(0);

        switch (type) {
            case EQUAL:
                if (isNull(value))
                    return expression.isNull();
                else
                    return expression.eq(Boolean.parseBoolean(value));
            case NOT_EQUAL:
                if (isNull(value))
                    return expression.isNotNull();
                else
                    return expression.ne(Boolean.parseBoolean(value));
            case IN:
                return expression.in(list.stream().map(Boolean::parseBoolean).toList());
            case NOT_IN:
                return expression.notIn(list.stream().map(Boolean::parseBoolean).toList());
            default:
                return null;
        }
    }

    public static BooleanExpression enums(final EnumPath<?> expression, final SearchOperation type,
            final List<String> values) {
        switch (type) {
            case EQUAL:
            case IN:
                if (values == null)
                    return expression.isNull();
                else
                    return expression.stringValue().in(values);
            case NOT_EQUAL:
            case NOT_IN:
                if (values == null)
                    return expression.isNotNull();
                else
                    return expression.stringValue().notIn(values);
            default:
                return null;
        }
    }

    /**
     * Valor sem hora ({@code 2026-02-10}) vale o dia inteiro, decidido valor a valor; com hora, e' exato. Em campo
     * {@code Instant} o valor pode trazer offset ou {@code Z}; sem eles (e nos dias inteiros) vale o fuso do servidor.
     */
    public static BooleanExpression dateTime(final TemporalExpression<? super Comparable<?>> expression,
            final SearchOperation type, final List<String> values) {
        final String first = values.get(0);
        if (isNull(first)) {
            if (type == SearchOperation.EQUAL)
                return expression.isNull();
            return type == SearchOperation.NOT_EQUAL ? expression.isNotNull() : null;
        }

        switch (type) {
            case GREATER_THAN_OR_EQUAL:
                return atOrAfter(expression, first);
            case GREATER_THAN:
                return after(expression, first);
            case LESS_THAN_OR_EQUAL:
                return atOrBefore(expression, first);
            case LESS_THAN:
                return before(expression, first);
            case EQUAL:
                return same(expression, first);
            case NOT_EQUAL:
                return different(expression, first);
            case BETWEEN:
                return atOrAfter(expression, first).and(atOrBefore(expression, values.get(1)));
            case IN:
                return values.stream().map(value -> same(expression, value)).reduce(BooleanExpression::or)
                        .orElseThrow();
            case NOT_IN:
                return values.stream().map(value -> different(expression, value)).reduce(BooleanExpression::and)
                        .orElseThrow();
            default:
                return null;
        }
    }

    private static BooleanExpression atOrAfter(final TemporalExpression<? super Comparable<?>> expression,
            final String value) {
        return expression.goe(isDateOnly(value) ? startOfDay(expression, value) : moment(expression, value));
    }

    private static BooleanExpression after(final TemporalExpression<? super Comparable<?>> expression,
            final String value) {
        return isDateOnly(value) ? expression.goe(startOfNextDay(expression, value))
                : expression.gt(moment(expression, value));
    }

    private static BooleanExpression before(final TemporalExpression<? super Comparable<?>> expression,
            final String value) {
        return expression.lt(isDateOnly(value) ? startOfDay(expression, value) : moment(expression, value));
    }

    private static BooleanExpression atOrBefore(final TemporalExpression<? super Comparable<?>> expression,
            final String value) {
        return isDateOnly(value) ? expression.lt(startOfNextDay(expression, value))
                : expression.loe(moment(expression, value));
    }

    private static BooleanExpression same(final TemporalExpression<? super Comparable<?>> expression,
            final String value) {
        return isDateOnly(value) ? atOrAfter(expression, value).and(atOrBefore(expression, value))
                : expression.eq(moment(expression, value));
    }

    private static BooleanExpression different(final TemporalExpression<? super Comparable<?>> expression,
            final String value) {
        return isDateOnly(value) ? before(expression, value).or(after(expression, value))
                : expression.ne(moment(expression, value));
    }

    private static boolean isDateOnly(final String value) {
        return !value.contains("T");
    }

    /** O valor com hora, no tipo do campo. */
    private static Comparable<?> moment(final TemporalExpression<?> expression, final String value) {
        if (!Instant.class.equals(expression.getType()))
            return LocalDateTime.parse(value);
        final TemporalAccessor parsed = DateTimeFormatter.ISO_DATE_TIME.parseBest(value, ZonedDateTime::from,
                LocalDateTime::from);
        return parsed instanceof ZonedDateTime zoned ? zoned.toInstant() : toInstant((LocalDateTime) parsed);
    }

    private static Comparable<?> startOfDay(final TemporalExpression<?> expression, final String date) {
        return midnight(expression, LocalDate.parse(date));
    }

    private static Comparable<?> startOfNextDay(final TemporalExpression<?> expression, final String date) {
        return midnight(expression, LocalDate.parse(date).plusDays(1));
    }

    private static Comparable<?> midnight(final TemporalExpression<?> expression, final LocalDate date) {
        final LocalDateTime start = date.atStartOfDay();
        return Instant.class.equals(expression.getType()) ? toInstant(start) : start;
    }

    private static Instant toInstant(final LocalDateTime value) {
        return value.atZone(ZoneId.systemDefault()).toInstant();
    }

    public static boolean isNull(final String value) {
        return "null".equalsIgnoreCase(value);
    }

    public static List<LocalDate> getDates(final List<String> list) {
        final List<LocalDate> returnList = new ArrayList<>();
        for (final String val : list)
            returnList.add(LocalDate.parse(val));
        return returnList;
    }

    public static List<LocalTime> getTimes(final List<String> list) {
        final List<LocalTime> returnList = new ArrayList<>();
        for (final String val : list)
            returnList.add(LocalTime.parse(val));
        return returnList;
    }

    private static Number getValue(final NumberExpression<?> expression, final List<String> values, final int i) {
        final Class<?> type = expression.getType();
        final String value = values.get(i);

        if (BigDecimal.class.equals(type))
            return new BigDecimal(value);
        if (Long.class.equals(type))
            return Long.parseLong(value);
        if (Integer.class.equals(type))
            return Integer.parseInt(value);
        if (Double.class.equals(type))
            return Double.parseDouble(value);
        if (Float.class.equals(type))
            return Float.parseFloat(value);
        if (Short.class.equals(type))
            return Short.parseShort(value);
        // Devolver null transformaria "==" em "IS NULL".
        throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_FILTER,
                "number type " + type.getSimpleName() + " cannot be filtered");
    }

    private static List<Number> getValues(final NumberExpression<?> expression, final List<String> values) {
        List<Number> returnValues = new ArrayList<>();

        for (int j = 0; j < values.size(); j++)
            returnValues.add(getValue(expression, values, j));

        return returnValues;
    }
}
