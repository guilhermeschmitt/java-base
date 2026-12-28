package br.com.guilherme.javabase.web.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import tools.jackson.databind.JsonNode;

@Sql(scripts = "/report-tables.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class DashboardWebTest extends ReportTestSupport {

    @Autowired
    private DashboardRepository dashboards;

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

    private static Map<String, Object> block(final Long reportId, final String width) {
        return map("reportId", reportId, "width", width);
    }

    private static Map<String, Object> saving(final String name, final List<?> blocks) {
        return map("name", name, "blocks", blocks);
    }

    private long report(final String token, final String name) throws Exception {
        return body(doPost(token, "/reports/saved", map("name", name, "definition", countBy("status")))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    private long create(final String token, final Map<String, Object> body) throws Exception {
        return body(doPost(token, "/dashboards", body).andExpect(status().isCreated())).get("id").asLong();
    }

    private JsonNode view(final String token, final long id) throws Exception {
        return body(doGet(token, "/dashboards/{id}", id).andExpect(status().isOk()));
    }

    private JsonNode list(final String token) throws Exception {
        return body(doGet(token, "/dashboards").andExpect(status().isOk()));
    }

    @Test
    void ownerCreatesFillsRenamesAndDeletes() throws Exception {
        final long report = report(bruno(), "R1");
        final long id = create(bruno(), saving(" Mine ", List.of()));
        doGet(bruno(), "/dashboards/{id}", id).andExpect(jsonPath("$.name").value("Mine"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE")).andExpect(jsonPath("$.ownerName").value("Bruno"))
                .andExpect(jsonPath("$.canEdit").value(true)).andExpect(jsonPath("$.blocks").isEmpty());

        doPut(bruno(), "/dashboards/{id}", saving("Renamed", List.of(block(report, null))), id)
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Renamed"))
                .andExpect(jsonPath("$.blocks[0].reportId").value(report))
                .andExpect(jsonPath("$.blocks[0].width").value("FULL"))
                .andExpect(jsonPath("$.blocks[0].status").value("OK"))
                .andExpect(jsonPath("$.blocks[0].report.name").value("R1"))
                .andExpect(jsonPath("$.blocks[0].report.definition.subject").value("tickets"));
        assertThat(list(bruno()).get("mine").get(0).get("blockCount").asInt()).isEqualTo(1);

        doDelete(bruno(), "/dashboards/{id}", id).andExpect(status().isNoContent());
        doGet(bruno(), "/dashboards/{id}", id).andExpect(status().isNotFound());
        assertThat(list(bruno()).get("mine")).isEmpty();
        assertThat(dashboards.findById(id)).get().extracting(Dashboard::getActive).isEqualTo(false);
    }

    @Test
    void anotherPersonAndAnotherClientGetNotFound() throws Exception {
        final long id = create(bruno(), saving("Mine", List.of()));
        for (final String stranger : List.of(carla(), ana(), admin(newClient()))) {
            doGet(stranger, "/dashboards/{id}", id).andExpect(status().isNotFound());
            doPut(stranger, "/dashboards/{id}", saving("x", List.of()), id).andExpect(status().isNotFound());
            doDelete(stranger, "/dashboards/{id}", id).andExpect(status().isNotFound());
            doPut(stranger, "/dashboards/{id}/default", null, id).andExpect(status().isNotFound());
            assertThat(list(stranger).get("mine")).isEmpty();
            assertThat(list(stranger).get("shared")).isEmpty();
        }
    }

    @Test
    void twelveBlocksAtMost() throws Exception {
        final long report = report(bruno(), "R1");
        final long id = create(bruno(), saving("Full", Collections.nCopies(12, block(report, null))));
        assertThat(view(bruno(), id).get("blocks")).hasSize(12);
        doPut(bruno(), "/dashboards/{id}", saving("Full", Collections.nCopies(13, block(report, null))), id)
                .andExpect(status().isBadRequest());
        doPost(bruno(), "/dashboards", saving("Too many", Collections.nCopies(13, block(report, null))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidBlocksAreRefused() throws Exception {
        final long mine = report(bruno(), "R1");
        final long foreign = report(carla(), "Private of Carla");
        final long otherClient = report(admin(newClient()), "Elsewhere");
        final List<Object> invalid = new ArrayList<>(List.of(List.of(block(foreign, null)),
                List.of(block(otherClient, null)), List.of(block(null, null)),
                List.of(map("reportKey", "unknown")), List.of(map("reportId", mine, "reportKey", "unknown")),
                List.of(map("reportId", mine, "width", "HUGE"))));
        invalid.add(Arrays.asList((Object) null));
        for (final Object blocks : invalid)
            doPost(bruno(), "/dashboards", map("name", "x", "blocks", blocks)).andExpect(status().isBadRequest());
        doPost(bruno(), "/dashboards", map("name", "x")).andExpect(status().isBadRequest());
        doPost(bruno(), "/dashboards", map("name", " ", "blocks", List.of())).andExpect(status().isBadRequest());
    }

    @Test
    void orderAndWidthAreKeptOnReopen() throws Exception {
        final long first = report(bruno(), "First");
        final long second = report(bruno(), "Second");
        final long third = report(bruno(), "Third");
        final long id = create(bruno(),
                saving("Layout", List.of(block(first, "HALF"), block(second, "THIRD"), block(third, "FULL"))));
        assertThat(layout(view(bruno(), id))).containsExactly(first + " HALF", second + " THIRD", third + " FULL");

        doPut(bruno(), "/dashboards/{id}",
                saving("Layout", List.of(block(third, "THIRD"), block(first, "HALF"), block(second, "FULL"))), id)
                .andExpect(status().isOk());
        assertThat(layout(view(bruno(), id))).containsExactly(third + " THIRD", first + " HALF", second + " FULL");

        doPut(bruno(), "/dashboards/{id}", saving("Layout", List.of(block(second, null))), id)
                .andExpect(status().isOk());
        assertThat(layout(view(bruno(), id))).containsExactly(second + " FULL");
    }

    private static List<String> layout(final JsonNode dashboard) {
        return dashboard.get("blocks").valueStream()
                .map(block -> block.get("reportId").asLong() + " " + block.get("width").asString()).toList();
    }

    private static Map<String, Object> sharing(final String visibility, final List<?> blocks, final Long... people) {
        return map("name", "Shared", "blocks", blocks, "visibility", visibility, "sharedWith", List.of(people));
    }

    @Test
    void sharedPersonReadsWithoutChanging() throws Exception {
        final long report = report(bruno(), "R1");
        final long id = create(bruno(), sharing("PRIVATE", List.of(block(report, null)), 3L, 2L));
        doGet(bruno(), "/dashboards/{id}", id).andExpect(jsonPath("$.sharedWith.length()").value(1));

        doGet(carla(), "/dashboards/{id}", id).andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit").value(false)).andExpect(jsonPath("$.canDelete").value(false))
                .andExpect(jsonPath("$.sharedWith").isEmpty())
                .andExpect(jsonPath("$.restrictedReports").isEmpty());
        assertThat(list(carla()).get("shared").get(0).get("id").asLong()).isEqualTo(id);
        doPut(carla(), "/dashboards/{id}", saving("x", List.of()), id).andExpect(status().isForbidden());
        doDelete(carla(), "/dashboards/{id}", id).andExpect(status().isForbidden());

        // Cada um marca a sua padrao.
        doPut(carla(), "/dashboards/{id}/default", null, id).andExpect(status().isNoContent());
        assertThat(view(carla(), id).get("isDefault").asBoolean()).isTrue();
        assertThat(view(bruno(), id).get("isDefault").asBoolean()).isFalse();

        // Quem nao esta' na lista, e outro cliente, nao sabem que existe.
        doGet(ana(), "/dashboards/{id}", id).andExpect(status().isNotFound());
        doGet(tokenOf(3L, newClient(), "CLIENT_USER", "CRUD", Map.of()), "/dashboards/{id}", id)
                .andExpect(status().isNotFound());

        doPut(bruno(), "/dashboards/{id}", sharing("PRIVATE", List.of()), id).andExpect(status().isOk());
        doGet(carla(), "/dashboards/{id}", id).andExpect(status().isNotFound());
        doPost(bruno(), "/dashboards", sharing("PRIVATE", List.of(), 99L)).andExpect(status().isBadRequest());
    }

    @Test
    void onlyWhoPublishesReportsPublishesDashboards() throws Exception {
        doPost(bruno(), "/dashboards", sharing("COMPANY", List.of())).andExpect(status().isForbidden());

        final long published = create(ana(), sharing("COMPANY", List.of()));
        doGet(bruno(), "/dashboards/{id}", published).andExpect(status().isOk())
                .andExpect(jsonPath("$.canEdit").value(false)).andExpect(jsonPath("$.canDelete").value(false));
        doDelete(bruno(), "/dashboards/{id}", published).andExpect(status().isForbidden());
        doGet(admin(newClient()), "/dashboards/{id}", published).andExpect(status().isNotFound());
        assertThat(list(carla()).get("shared")).hasSize(1);
    }

    @Test
    void theClientAdminDeletesPublishedDashboardsOfOthers() throws Exception {
        final String manager = tokenOf(2L, client, "CLIENT_USER", "CRUD",
                Map.of("departmentId", 1, "managedDepartments", List.of(1)));
        final long published = create(manager, sharing("COMPANY", List.of()));
        doDelete(ana(), "/dashboards/{id}", published).andExpect(status().isNoContent());
    }

    @Test
    void sharingDoesNotOpenTheReportsAndWarnsTheOwner() throws Exception {
        final long hidden = report(bruno(), "Only mine");
        final long open = report(bruno(), "With Carla");
        doPut(bruno(), "/reports/saved/{id}",
                map("name", "With Carla", "definition", countBy("status"), "sharedWith", List.of(3L)), open)
                .andExpect(status().isOk());

        final long id = create(bruno(), sharing("PRIVATE", List.of(block(hidden, null), block(open, null)), 3L));
        assertThat(view(bruno(), id).get("restrictedReports").valueStream().map(JsonNode::asString).toList())
                .containsExactly("Only mine");

        final JsonNode seen = view(carla(), id);
        assertThat(seen.get("blocks").get(0).get("status").asString()).isEqualTo("NO_ACCESS");
        assertThat(seen.get("blocks").get(0).get("report").isNull()).isTrue();
        assertThat(seen.toString()).doesNotContain("Only mine");
        assertThat(seen.get("blocks").get(1).get("status").asString()).isEqualTo("OK");
    }

    @Test
    void aDeletedReportLeavesAMissingBlockThatCanStayOrGo() throws Exception {
        final long report = report(bruno(), "Short lived");
        final long id = create(bruno(), saving("D", List.of(block(report, null))));
        doDelete(bruno(), "/reports/saved/{id}", report).andExpect(status().isNoContent());

        assertThat(view(bruno(), id).get("blocks").get(0).get("status").asString()).isEqualTo("MISSING");
        doPut(bruno(), "/dashboards/{id}", saving("Renamed", List.of(block(report, "HALF"))), id)
                .andExpect(status().isOk()).andExpect(jsonPath("$.blocks[0].status").value("MISSING"));
        doPost(bruno(), "/dashboards", saving("Other", List.of(block(report, null))))
                .andExpect(status().isBadRequest());
        doPut(bruno(), "/dashboards/{id}", saving("Renamed", List.of()), id).andExpect(status().isOk())
                .andExpect(jsonPath("$.blocks").isEmpty());
    }

    @Test
    void eachPersonHasOneDefault() throws Exception {
        final long first = create(bruno(), saving("A", List.of()));
        final long second = create(bruno(), saving("B", List.of()));
        doPut(bruno(), "/dashboards/{id}/default", null, first).andExpect(status().isNoContent());
        doPut(bruno(), "/dashboards/{id}/default", null, second).andExpect(status().isNoContent());
        doPut(bruno(), "/dashboards/{id}/default", null, second).andExpect(status().isNoContent());

        assertThat(list(bruno()).get("mine").valueStream().map(item -> item.get("isDefault").asBoolean()).toList())
                .containsExactly(false, true);
        assertThat(view(bruno(), second).get("isDefault").asBoolean()).isTrue();

        doDelete(bruno(), "/dashboards/{id}/default", second).andExpect(status().isNoContent());
        assertThat(view(bruno(), second).get("isDefault").asBoolean()).isFalse();
    }

    @Test
    void eachOperationAsksForItsPermission() throws Exception {
        final long id = create(bruno(), saving("Mine", List.of()));
        final String reader = tokenOf(2L, client, "CLIENT_USER", "R", Map.of());
        doGet(reader, "/dashboards").andExpect(status().isOk());
        doGet(reader, "/dashboards/{id}", id).andExpect(status().isOk());
        doPut(reader, "/dashboards/{id}/default", null, id).andExpect(status().isNoContent());
        doPost(reader, "/dashboards", saving("x", List.of())).andExpect(status().isForbidden());
        doPut(reader, "/dashboards/{id}", saving("x", List.of()), id).andExpect(status().isForbidden());
        doDelete(reader, "/dashboards/{id}", id).andExpect(status().isForbidden());

        final String none = tokenOf(2L, client, "CLIENT_USER", "", Map.of());
        doGet(none, "/dashboards").andExpect(status().isForbidden());
        doGet(tokenOf(2L, client, "USER", "CRUD", Map.of()), "/dashboards").andExpect(status().isForbidden());
    }
}
