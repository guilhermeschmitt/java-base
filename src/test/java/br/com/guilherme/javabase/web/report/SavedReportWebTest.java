package br.com.guilherme.javabase.web.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import tools.jackson.databind.JsonNode;

@Sql(scripts = "/report-tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class SavedReportWebTest extends ReportTestSupport {

    @Autowired
    private SavedReportRepository reports;

    private final long client = newClient();

    // Ana (1) e' CLIENT_ADMIN; Bruno (2) e Carla (3), CLIENT_USER.
    private String ana() {
        return admin(client);
    }

    private String bruno() {
        return tokenOf(2L, client, "CLIENT_USER", "CRUD", Map.of());
    }

    private String carla() {
        return tokenOf(3L, client, "CLIENT_USER", "CRUD", Map.of());
    }

    private static Map<String, Object> saving(final String name, final String visibility, final Long... sharedWith) {
        return map("name", name, "description", "d", "definition", countBy("status"), "visibility", visibility,
                "sharedWith", List.of(sharedWith));
    }

    private long create(final String token, final Map<String, Object> body) throws Exception {
        return body(doPost(token, "/reports/saved", body).andExpect(status().isCreated())).get("id").asLong();
    }

    private JsonNode list(final String token) throws Exception {
        return body(doGet(token, "/reports/saved").andExpect(status().isOk()));
    }

    @Test
    void ownerSeesAndEditsAPrivateReport() throws Exception {
        final long id = create(bruno(), map("name", " Mine ", "definition", countBy("status")));
        doGet(bruno(), "/reports/saved/{id}", id).andExpect(jsonPath("$.name").value("Mine"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.ownerId").value(2))
                .andExpect(jsonPath("$.ownerName").value("Bruno"))
                .andExpect(jsonPath("$.canEdit").value(true))
                .andExpect(jsonPath("$.canDelete").value(true))
                .andExpect(jsonPath("$.definition.groupBy[0].field").value("status"))
                .andExpect(jsonPath("$.invalidFields").isEmpty());

        // Estranho, inclusive o CLIENT_ADMIN: nem sabe que existe.
        for (final String stranger : List.of(carla(), ana(), admin(newClient()))) {
            doGet(stranger, "/reports/saved/{id}", id).andExpect(status().isNotFound());
            doPut(stranger, "/reports/saved/{id}", saving("x", "PRIVATE"), id).andExpect(status().isNotFound());
            doDelete(stranger, "/reports/saved/{id}", id).andExpect(status().isNotFound());
            doPost(stranger, "/reports/saved/{id}/clone", null, id).andExpect(status().isNotFound());
        }
        assertThat(list(carla()).get("mine")).isEmpty();
        assertThat(list(carla()).get("shared")).isEmpty();

        doPut(bruno(), "/reports/saved/{id}", saving("Renamed", "PRIVATE"), id).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed"));
        doDelete(bruno(), "/reports/saved/{id}", id).andExpect(status().isNoContent());
        doGet(bruno(), "/reports/saved/{id}", id).andExpect(status().isNotFound());
        assertThat(list(bruno()).get("mine")).isEmpty();
        assertThat(reports.findById(id)).get().extracting(SavedReport::getActive).isEqualTo(false);
    }

    @Test
    void resultFilterIsSavedAndReadBack() throws Exception {
        final Map<String, Object> definition = countBy("status");
        definition.put("having", List.of(having("COUNT", "GT", "10"),
                map("key", "COUNT", "operator", "LT", "values", List.of(), "askOnRun", true)));
        final long id = create(bruno(), map("name", "Big", "definition", definition));
        doGet(bruno(), "/reports/saved/{id}", id).andExpect(jsonPath("$.definition.having[0].key").value("COUNT"))
                .andExpect(jsonPath("$.definition.having[0].operator").value("GT"))
                .andExpect(jsonPath("$.definition.having[0].values[0]").value("10"))
                .andExpect(jsonPath("$.definition.having[1].askOnRun").value(true))
                .andExpect(jsonPath("$.invalidFields").isEmpty());

        final Map<String, Object> wrong = countBy();
        wrong.put("having", List.of(having("COUNT", "GT", "10")));
        doPost(bruno(), "/reports/saved", map("name", "Wrong", "definition", wrong))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reportSavedBeforeTheResultFilterStillOpens() throws Exception {
        final long id = create(bruno(), saving("Old", "PRIVATE"));
        final SavedReport report = reports.findById(id).orElseThrow();
        report.setDefinition("{\"subject\":\"tickets\",\"groupBy\":[{\"field\":\"status\"}],"
                + "\"values\":[{\"aggregation\":\"COUNT\"}],\"output\":\"TABLE\"}");
        reports.save(report);
        doGet(bruno(), "/reports/saved/{id}", id).andExpect(status().isOk())
                .andExpect(jsonPath("$.definition.having").isEmpty());
    }

    @Test
    void sharedPersonReadsAndClonesButDoesNotChange() throws Exception {
        final long id = create(bruno(), saving("Shared", "PRIVATE", 3L, 2L));
        doGet(bruno(), "/reports/saved/{id}", id).andExpect(jsonPath("$.sharedWith[0]").value(3))
                .andExpect(jsonPath("$.sharedWith.length()").value(1));

        doGet(carla(), "/reports/saved/{id}", id).andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit").value(false))
                .andExpect(jsonPath("$.canDelete").value(false))
                .andExpect(jsonPath("$.sharedWith").isEmpty());
        assertThat(list(carla()).get("shared").get(0).get("id").asLong()).isEqualTo(id);
        doPut(carla(), "/reports/saved/{id}", saving("x", "PRIVATE"), id).andExpect(status().isForbidden());
        doDelete(carla(), "/reports/saved/{id}", id).andExpect(status().isForbidden());
        doGet(ana(), "/reports/saved/{id}", id).andExpect(status().isNotFound());

        doPost(carla(), "/reports/saved/{id}/clone", null, id).andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Shared (copy)"))
                .andExpect(jsonPath("$.ownerId").value(3))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.sharedWith").isEmpty())
                .andExpect(jsonPath("$.canEdit").value(true));

        // Deixou de compartilhar.
        doPut(bruno(), "/reports/saved/{id}", saving("Shared", "PRIVATE"), id).andExpect(status().isOk())
                .andExpect(jsonPath("$.sharedWith").isEmpty());
        doGet(carla(), "/reports/saved/{id}", id).andExpect(status().isNotFound());
    }

    @Test
    void onlyAdminAndManagersPublish() throws Exception {
        doPost(bruno(), "/reports/saved", saving("No", "COMPANY")).andExpect(status().isForbidden());
        final long id = create(bruno(), saving("Draft", "PRIVATE"));
        doPut(bruno(), "/reports/saved/{id}", saving("No", "COMPANY"), id).andExpect(status().isForbidden());

        final String manager = tokenOf(2L, client, "CLIENT_USER", "CRUD",
                Map.of("managedDepartments", List.of(4)));
        doPut(manager, "/reports/saved/{id}", saving("Published", "COMPANY"), id).andExpect(status().isOk());
        assertThat(list(carla()).get("shared").get(0).get("ownerName").asString()).isEqualTo("Bruno");
        doDelete(carla(), "/reports/saved/{id}", id).andExpect(status().isForbidden());

        // O CLIENT_ADMIN nao altera o alheio, mas exclui o publicado.
        doGet(ana(), "/reports/saved/{id}", id).andExpect(jsonPath("$.canDelete").value(true))
                .andExpect(jsonPath("$.canEdit").value(false));
        doPut(ana(), "/reports/saved/{id}", saving("x", "PRIVATE"), id).andExpect(status().isForbidden());
        doDelete(ana(), "/reports/saved/{id}", id).andExpect(status().isNoContent());
        doGet(carla(), "/reports/saved/{id}", id).andExpect(status().isNotFound());
    }

    @Test
    void otherClientSeesNothingOfACompanyReport() throws Exception {
        final long id = create(ana(), saving("Company", "COMPANY"));
        final String outsider = admin(newClient());
        doGet(outsider, "/reports/saved/{id}", id).andExpect(status().isNotFound());
        doDelete(outsider, "/reports/saved/{id}", id).andExpect(status().isNotFound());
        assertThat(list(outsider).get("shared")).isEmpty();
    }

    @Test
    void standardReportsCannotChangeButCanBeCloned() throws Exception {
        final JsonNode standard = list(bruno()).get("standard").get(0);
        assertThat(standard.get("key").asString()).isEqualTo("tickets-by-status");
        assertThat(standard.get("id").isNull()).isTrue();
        assertThat(standard.get("ownerId").isNull()).isTrue();
        assertThat(standard.get("canEdit").asBoolean()).isFalse();
        assertThat(standard.get("canDelete").asBoolean()).isFalse();
        assertThat(standard.get("definition").get("defaultPeriod").asString()).isEqualTo("LAST_3_MONTHS");

        doPost(bruno(), "/reports/standard/{key}/clone", null, "tickets-by-status").andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Tickets by status (copy)"))
                .andExpect(jsonPath("$.ownerId").value(2))
                .andExpect(jsonPath("$.key").isEmpty())
                .andExpect(jsonPath("$.definition.output").value("BAR"));
        doPost(bruno(), "/reports/standard/{key}/clone", null, "nope").andExpect(status().isNotFound());
    }

    @Test
    void removedFieldIsListedAndMustBeFixedToRun() throws Exception {
        final long id = create(bruno(), saving("Old", "PRIVATE"));
        final SavedReport stored = reports.findById(id).orElseThrow();
        stored.setDefinition(stored.getDefinition().replace("\"status\"", "\"priority\""));
        reports.save(stored);

        final JsonNode opened = body(doGet(bruno(), "/reports/saved/{id}", id).andExpect(status().isOk()));
        assertThat(opened.get("invalidFields").toString()).isEqualTo("[\"priority\"]");
        doPost(bruno(), "/reports/run", map("definition", opened.get("definition"), "period",
                map("from", "2026-01-01", "to", "2026-12-31"))).andExpect(status().isBadRequest());
        doPut(bruno(), "/reports/saved/{id}", map("name", "Old", "definition", opened.get("definition")), id)
                .andExpect(status().isBadRequest());
        doPost(bruno(), "/reports/saved/{id}/clone", null, id).andExpect(status().isCreated())
                .andExpect(jsonPath("$.invalidFields[0]").value("priority"));
        doPut(bruno(), "/reports/saved/{id}", saving("Old", "PRIVATE"), id).andExpect(status().isOk())
                .andExpect(jsonPath("$.invalidFields").isEmpty());
    }

    @Test
    void savesAQuestionToAskOnRunAndRejectsBadInput() throws Exception {
        final Map<String, Object> definition = countBy();
        definition.put("filters", List.of(map("field", "status", "operator", "EQ", "values", List.of(), "askOnRun",
                true)));
        create(bruno(), map("name", "Ask", "definition", definition));

        final Map<String, Object> wrong = countBy("secret");
        for (final Map<String, Object> body : List.of(map("name", " ", "definition", countBy()),
                map("name", "x".repeat(101), "definition", countBy()), map("name", "x"),
                map("name", "x", "definition", wrong), saving("x", "PUBLIC"), saving("x", "PRIVATE", 99L)))
            doPost(bruno(), "/reports/saved", body).andExpect(status().isBadRequest());
    }

    @Test
    void shareOptionsAreTheTeamWithoutWhoAsks() throws Exception {
        doGet(bruno(), "/reports/share-options").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Ana"))
                .andExpect(jsonPath("$[1].id").value(3))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void eachOperationNeedsItsPermission() throws Exception {
        final long id = create(bruno(), saving("Perm", "PRIVATE"));
        final String reader = tokenOf(2L, client, "CLIENT_USER", "R", Map.of());
        doGet(reader, "/reports/saved").andExpect(status().isOk());
        doPost(reader, "/reports/saved", saving("x", "PRIVATE")).andExpect(status().isForbidden());
        doPost(reader, "/reports/saved/{id}/clone", null, id).andExpect(status().isForbidden());
        doPost(reader, "/reports/standard/{key}/clone", null, "tickets-by-status").andExpect(status().isForbidden());
        doPut(reader, "/reports/saved/{id}", saving("x", "PRIVATE"), id).andExpect(status().isForbidden());
        doDelete(reader, "/reports/saved/{id}", id).andExpect(status().isForbidden());

        final String writer = tokenOf(2L, client, "CLIENT_USER", "CUD", Map.of());
        doGet(writer, "/reports/saved").andExpect(status().isForbidden());
        doGet(writer, "/reports/saved/{id}", id).andExpect(status().isForbidden());
        doGet(writer, "/reports/share-options").andExpect(status().isForbidden());
        doGet(token(2L, client, "USER"), "/reports/saved").andExpect(status().isForbidden());
    }
}
