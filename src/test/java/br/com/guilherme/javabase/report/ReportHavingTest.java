package br.com.guilherme.javabase.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.Group;
import br.com.guilherme.javabase.report.ReportDefinition.Having;
import br.com.guilherme.javabase.report.ReportDefinition.Operator;
import br.com.guilherme.javabase.report.ReportDefinition.Output;
import br.com.guilherme.javabase.report.ReportDefinition.Value;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Filtro pelo resultado: validacao contra o catalogo e leitura do JSON. */
class ReportHavingTest {

    private static final List<Value> VALUES = List.of(new Value(Aggregation.COUNT, null),
            new Value(Aggregation.COUNT, "name"), new Value(Aggregation.SUM, "cost"),
            new Value(Aggregation.AVG, "cost"), new Value(Aggregation.MIN, "cost"),
            new Value(Aggregation.MAX, "dueDate"), new Value(Aggregation.MIN, "doneAt"));

    private final ReportCatalog catalog = new ReportCatalog(List.of(ReportSubject.builder("items", "Items", "items", "i")
            .field(ReportField.text("name", "Name", "i.name").groupable().aggregations(Aggregation.COUNT))
            .field(ReportField.number("cost", "Cost", "i.cost")
                    .aggregations(Aggregation.SUM, Aggregation.AVG, Aggregation.MIN))
            .field(ReportField.date("dueDate", "Due date", "i.due_date").aggregations(Aggregation.MAX))
            .field(ReportField.dateTime("doneAt", "Done at", "i.done_at").aggregations(Aggregation.MIN))
            .field(ReportField.date("createdAt", "Created at", "i.created_at"))
            .period("createdAt")
            .visibility(user -> "TRUE")
            .build()));

    private final ObjectMapper mapper = JsonMapper.builder().build();

    private static Having having(final String key, final Operator operator, final String... values) {
        return new Having(key, operator, List.of(values), false);
    }

    private static ReportDefinition grouped(final Having... having) {
        return new ReportDefinition("items", List.of(new Group("name")), VALUES, null, null, null, Output.TABLE, null,
                List.of(having));
    }

    private List<String> errors(final ReportDefinition definition) {
        return ReportDefinitionValidator.errors(catalog, definition, true);
    }

    @Test
    void acceptsEveryKindOfResult() {
        assertThat(errors(grouped(having("COUNT", Operator.GT, "10"), having("COUNT:name", Operator.EQ, "1"),
                having("SUM:cost", Operator.NE, "1.5"), having("AVG:cost", Operator.BETWEEN, "1", "2"),
                having("MIN:cost", Operator.LE, "-3"), having("MAX:dueDate", Operator.GE, "2026-01-01"),
                having("MIN:doneAt", Operator.LT, "2026-01-01T10:00:00"),
                having("MIN:doneAt", Operator.EQ, "2026-01-01"), having("COUNT", Operator.LT, "20")))).isEmpty();
    }

    @Test
    void onlyForGroupedResults() {
        final List<Having> having = List.of(having("COUNT", Operator.GT, "1"));
        final ReportDefinition total = new ReportDefinition("items", null, VALUES, null, null, null, Output.TABLE,
                null, having);
        final ReportDefinition listing = new ReportDefinition("items", null, null, List.of("name"), null, null,
                Output.TABLE, null, having);
        assertThat(errors(total)).containsExactly("result filters need grouping");
        assertThat(errors(listing)).contains("result filters need grouping");
    }

    @Test
    void rejectsUnknownKeysAndOperators() {
        for (final String key : new String[] { "SUM:name", "cost", "name", "count", null })
            assertThat(errors(grouped(having(key, Operator.GT, "1")))).containsExactly(
                    "unknown result filter: " + key);
        for (final Operator operator : new Operator[] { Operator.IN, Operator.NOT_IN, Operator.CONTAINS,
                Operator.IS_NULL, Operator.NOT_NULL, null })
            assertThat(errors(grouped(having("COUNT", operator, "1"))))
                    .containsExactly("operator not allowed for COUNT: " + operator);
    }

    @Test
    void checksTheAmountAndTheTypeOfTheValues() {
        for (final Having wrong : List.of(having("COUNT", Operator.GT), having("COUNT", Operator.GT, "1", "2"),
                having("COUNT", Operator.BETWEEN, "1")))
            assertThat(errors(grouped(wrong))).containsExactly("wrong number of values for COUNT");
        for (final Having wrong : List.of(having("COUNT", Operator.GT, "ten"),
                having("COUNT:name", Operator.GT, "Ana"), having("SUM:cost", Operator.GT, "2026-01-01"),
                having("MIN:cost", Operator.GT, "1e9"), having("MAX:dueDate", Operator.GT, "10"),
                having("MAX:dueDate", Operator.GT, "2026-01-01T10:00:00"),
                having("MIN:doneAt", Operator.BETWEEN, "2026-01-01", "soon")))
            assertThat(errors(grouped(wrong))).containsExactly("invalid value for " + wrong.key());
    }

    @Test
    void atMostTenConditions() {
        final Having one = having("COUNT", Operator.GT, "1");
        assertThat(errors(grouped(Collections.nCopies(10, one).toArray(Having[]::new)))).isEmpty();
        assertThat(errors(grouped(Collections.nCopies(11, one).toArray(Having[]::new))))
                .containsExactly("at most 10 result filters");
    }

    @Test
    void valueAskedOnRunIsOnlyRequiredToRun() {
        final ReportDefinition asked = grouped(new Having("COUNT", Operator.GT, null, true));
        assertThat(ReportDefinitionValidator.errors(catalog, asked, false)).isEmpty();
        assertThat(errors(asked)).containsExactly("wrong number of values for COUNT");
    }

    @Test
    void readsJsonWithAndWithoutHaving() {
        final String old = "{\"subject\":\"items\",\"groupBy\":[{\"field\":\"name\"}],"
                + "\"values\":[{\"aggregation\":\"COUNT\"}],\"output\":\"TABLE\"";
        assertThat(mapper.readValue(old + "}", ReportDefinition.class).having()).isEmpty();
        assertThat(mapper.readValue(old + ",\"having\":null}", ReportDefinition.class).having()).isEmpty();

        final ReportDefinition read = mapper.readValue(
                old + ",\"having\":[{\"key\":\"COUNT\",\"operator\":\"GT\",\"values\":[\"10\"]},null]}",
                ReportDefinition.class);
        assertThat(read.having()).containsExactly(having("COUNT", Operator.GT, "10"));
        assertThat(mapper.readValue(mapper.writeValueAsString(read), ReportDefinition.class)).isEqualTo(read);
    }
}
