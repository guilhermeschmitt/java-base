package br.com.guilherme.javabase.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.Value;

/** Converte o texto de um filtro no valor que vai como parametro da consulta. */
final class ReportValues {

    private static final Pattern NUMBER = Pattern.compile("-?\\d{1,15}(\\.\\d{1,10})?");
    private static final int MAX_TEXT = 255;

    private ReportValues() {
    }

    /**
     * O tipo com que um resultado agregado e' comparado: {@code MIN} e {@code MAX} seguem o campo, o resto e'
     * numero. Nulo se o campo nao esta' no assunto.
     */
    static ReportField resultField(final ReportSubject subject, final Value value) {
        if (value.aggregation() == Aggregation.MIN || value.aggregation() == Aggregation.MAX)
            return subject.field(value.field());
        return ReportField.number(value.key(), value.key(), "NULL");
    }

    /**
     * @return o valor tipado; num campo data e hora, um {@link LocalDate} (valor sem hora) vale o dia inteiro.
     * @throws IllegalArgumentException valor que nao serve para o campo.
     */
    static Object parse(final ReportField field, final String text) {
        if (text == null || text.length() > MAX_TEXT || text.indexOf('\0') >= 0)
            throw new IllegalArgumentException();
        return switch (field.type()) {
        case TEXT -> text;
        case NUMBER -> number(text);
        case DATE -> date(text);
        case DATETIME -> text.indexOf('T') < 0 ? date(text) : dateTime(text);
        case BOOLEAN -> bool(text);
        case ENUM -> option(field, text);
        };
    }

    private static BigDecimal number(final String text) {
        if (!NUMBER.matcher(text).matches())
            throw new IllegalArgumentException();
        return new BigDecimal(text);
    }

    private static LocalDate date(final String text) {
        try {
            return requireYear(LocalDate.parse(text));
        } catch (final DateTimeParseException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static LocalDateTime dateTime(final String text) {
        try {
            final LocalDateTime value = LocalDateTime.parse(text);
            requireYear(value.toLocalDate());
            return value;
        } catch (final DateTimeParseException e) {
            throw new IllegalArgumentException(e);
        }
    }

    // Anos fora disto estouram os limites do banco.
    static LocalDate requireYear(final LocalDate date) {
        if (date.getYear() < 1900 || date.getYear() > 2999)
            throw new IllegalArgumentException();
        return date;
    }

    private static Boolean bool(final String text) {
        if (!"true".equals(text) && !"false".equals(text))
            throw new IllegalArgumentException();
        return Boolean.valueOf(text);
    }

    private static String option(final ReportField field, final String text) {
        if (!field.options().isEmpty() && field.options().stream().noneMatch(o -> o.value().equals(text)))
            throw new IllegalArgumentException();
        return text;
    }
}
