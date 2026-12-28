package br.com.guilherme.javabase.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.Output;
import br.com.guilherme.javabase.report.ReportDefinition.Value;

/** Erro no catalogo derruba a inicializacao; definicao antiga aponta o que sumiu. */
class ReportDeclarationTest {

    private static ReportSubject.Builder subject() {
        return ReportSubject.builder("items", "Items", "items", "i")
                .field(ReportField.date("createdAt", "Created at", "i.created_at"))
                .period("createdAt")
                .visibility(user -> "TRUE");
    }

    @Test
    void everyTableOfHandWrittenSqlNeedsTheClient() {
        assertThatThrownBy(() -> subject().totals("w", "SELECT item_id, COUNT(*) FROM work GROUP BY item_id",
                "item_id", "i.id")).hasMessageContaining("client_id");
        assertThatThrownBy(() -> subject().totals("w",
                "SELECT item_id FROM work w JOIN tasks t ON t.id = w.task_id WHERE w.client_id = :clientId "
                        + "GROUP BY item_id",
                "item_id", "i.id")).hasMessageContaining("client_id");
        assertThatThrownBy(() -> subject().field(ReportField.number("n", "N", "(SELECT COUNT(*) FROM work)")))
                .hasMessageContaining("client_id");
        assertThatThrownBy(() -> subject().where("EXISTS (SELECT 1 FROM work)")).hasMessageContaining("client_id");

        SqlFragments.requireTenantFilter("EXTRACT(EPOCH FROM i.done_at - i.created_at) / 3600");
        SqlFragments.requireTenantFilter("i.a IS DISTINCT FROM i.b AND i.note = 'from here'");
        SqlFragments.requireTenantFilter("EXISTS (SELECT 1 FROM work w WHERE w.client_id = :clientId)");
    }

    @Test
    void incompleteDeclarationsFail() {
        assertThatThrownBy(() -> ReportSubject.builder("items", "Items", "items", "i").build())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> subject().join("types", "i", "i.type_id")).hasMessageContaining("Duplicate alias");
        assertThatThrownBy(() -> ReportField.text("a", "A", "i.a").aggregations(Aggregation.SUM))
                .isInstanceOf(IllegalStateException.class);
        final ReportDefinition wrong = new ReportDefinition("items", null, List.of(new Value(Aggregation.SUM, "x")),
                null, null, null, Output.TABLE, null);
        assertThatThrownBy(() -> new ReportCatalog(List.of(subject().build()),
                List.of(new StandardReport("s", "S", "", wrong)))).hasMessageContaining("Invalid standard report");
    }

    @Test
    void listsTheFieldsThatLeftTheCatalog() {
        final ReportCatalog catalog = new ReportCatalog(List.of(subject().build()));
        final ReportDefinition saved = new ReportDefinition("items",
                List.of(new ReportDefinition.Group("gone"), new ReportDefinition.Group("createdAt")),
                List.of(new Value(Aggregation.SUM, "cost"), new Value(Aggregation.COUNT, null)), null,
                List.of(new ReportDefinition.Filter("createdAt", ReportDefinition.Operator.IS_NULL, null, false)),
                null, Output.TABLE, null);
        assertThat(ReportDefinitionValidator.invalidFields(catalog, saved)).containsExactly("gone", "createdAt", "cost");
        assertThat(ReportDefinitionValidator.invalidFields(catalog,
                new ReportDefinition("removed", null, null, null, null, null, null, null))).containsExactly("removed");
    }
}
