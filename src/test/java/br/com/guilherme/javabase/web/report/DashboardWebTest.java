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
