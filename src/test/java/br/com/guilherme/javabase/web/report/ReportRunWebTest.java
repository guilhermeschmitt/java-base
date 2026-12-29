package br.com.guilherme.javabase.web.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;

class ReportRunWebTest extends ReportTestSupport {

    private static final LocalDateTime JAN = LocalDateTime.of(2026, 1, 10, 9, 0);
    private static final LocalDateTime MAR = LocalDateTime.of(2026, 3, 5, 15, 30);

    @Autowired
    private JdbcTemplate jdbc;

    /** Tres tickets: A (10, hardware, aberto, 90 min), B (30, hardware, concluido), C (sem custo, sem categoria). */
    private long scenario() {
        final long client = newClient();
        final TicketCategory hardware = category(client, "Hardware");
        final Ticket a = ticket(client, "A", "OPEN", JAN);
        a.setCost(new BigDecimal("10"));
        a.setCategoryId(hardware.getId());
        a.setDueDate(LocalDate.of(2026, 2, 1));
        a.setUrgent(true);
        tickets.save(a);
        work(client, a, 60);
        work(client, a, 30);
        final Ticket b = ticket(client, "B", "DONE", MAR);
        b.setCost(new BigDecimal("30"));
        b.setCategoryId(hardware.getId());
        b.setDueDate(LocalDate.of(2026, 4, 1));
        b.setUrgent(false);
        b.setClosedAt(MAR.atZone(ZoneId.systemDefault()).toInstant());
        tickets.save(b);
        ticket(client, "C", "CANCELLED", MAR.plusDays(1));
        return client;
    }

    private JsonNode rows(final String token, final Map<String, Object> definition) throws Exception {
        return body(doPost(token, "/reports/run", run(definition)).andExpect(status().isOk())).get("rows");
    }

    private String json(final Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private void assertRows(final long client, final Map<String, Object> definition, final String expected)
            throws Exception {
        assertThat(rows(admin(client), definition)).isEqualTo(objectMapper.readTree(expected));
    }

    @Test
    void catalogListsSubjectsAndFields() throws Exception {
        final long client = newClient();
        final JsonNode catalog = body(doGet(admin(client), "/reports/catalog").andExpect(status().isOk()));
        assertThat(catalog.get("canPublish").asBoolean()).isTrue();
        assertThat(catalog.get("maxRows").asInt()).isEqualTo(5000);
        final JsonNode tickets = catalog.get("subjects").get(0);
        assertThat(tickets.get("key").asString()).isEqualTo("tickets");
        assertThat(tickets.get("periodField").asString()).isEqualTo("openedAt");
        assertThat(tickets.get("fields").get(1).toString()).contains("\"type\":\"ENUM\"",
                "\"options\":[{\"value\":\"OPEN\",\"label\":\"Open\"}", "\"aggregations\":[\"COUNT\"]",
                "\"unit\":null");
        doGet(tokenOf(2L, client, "CLIENT_USER", "R", Map.of()), "/reports/catalog")
                .andExpect(jsonPath("$.canPublish").value(false));
        doGet(tokenOf(2L, client, "CLIENT_USER", "R", Map.of("managedDepartments", List.of(5))), "/reports/catalog")
                .andExpect(jsonPath("$.canPublish").value(true));
    }

    @Test
    void recordsWithTheSameNameStayInSeparateRows() throws Exception {
        final long client = newClient();
        final long first = category(client, "Hardware").getId();
        final long second = category(client, "Hardware").getId();
        final long network = category(client, "Network").getId();
        for (final long id : new long[] { first, second, second, network }) {
            final Ticket ticket = ticket(client, "T", "OPEN", JAN);
            ticket.setCategoryId(id);
            tickets.save(ticket);
        }
        ticket(client, "No category", "OPEN", JAN);
        assertRows(client, countBy("category"), "[[\"Hardware (#" + first + ")\",1],[\"Hardware (#" + second
                + ")\",2],[\"Network\",1],[null,1]]");
    }

    @Test
    void everyAggregation() throws Exception {
        final long client = scenario();
        final Map<String, Object> definition = countBy();
        definition.put("values", List.of(value("COUNT", null), value("COUNT", "cost"), value("SUM", "cost"),
                value("AVG", "cost"), value("MIN", "cost"), value("MAX", "cost"), value("SUM", "workedHours"),
                value("MIN", "dueDate"), value("MAX", "dueDate")));
        final JsonNode result = body(doPost(admin(client), "/reports/run", run(definition))
                .andExpect(status().isOk()));
        assertThat(result.get("rows")).isEqualTo(objectMapper
                .readTree("[[3,2,40.00,20.00,10.00,30.00,1.50,\"2026-02-01\",\"2026-04-01\"]]"));
        assertThat(result.get("truncated").asBoolean()).isFalse();
        assertThat(result.get("columns").get(0).toString()).contains("\"key\":\"COUNT\"", "\"role\":\"VALUE\"");
        assertThat(result.get("columns").get(6).toString()).contains("\"key\":\"SUM:workedHours\"",
                "\"unit\":\"HOURS\"");
        assertThat(result.get("columns").get(7).get("type").asString()).isEqualTo("DATE");
    }

    @Test
    void groupsByValueAndByDate() throws Exception {
        final long client = scenario();
        assertRows(client, countBy("status"), "[[\"CANCELLED\",1],[\"DONE\",1],[\"OPEN\",1]]");
        assertRows(client, countBy("category"), "[[\"Hardware\",2],[null,1]]");
        assertRows(client, countBy("urgent", "status"),
                "[[false,\"DONE\",1],[true,\"OPEN\",1],[null,\"CANCELLED\",1]]");

        final Map<String, Object> definition = countBy();
        definition.put("groupBy", List.of(group("openedAt", "DAY")));
        assertRows(client, definition, "[[\"2026-01-10\",1],[\"2026-03-05\",1],[\"2026-03-06\",1]]");
        definition.put("groupBy", List.of(group("openedAt", "MONTH")));
        assertRows(client, definition, "[[\"2026-01\",1],[\"2026-03\",2]]");
        definition.put("groupBy", List.of(group("openedAt", "YEAR")));
        assertRows(client, definition, "[[\"2026\",3]]");

        definition.put("groupBy", List.of(group("openedAt", "MONTH"), group("late", null)));
        definition.put("sort", List.of(map("key", "openedAt", "direction", "DESC")));
        assertThat(rows(admin(client), definition).get(0).toString()).startsWith("[\"2026-03\"");
    }

    @Test
    void columnWithTimeZoneIsGroupedInTheApplicationZone() throws Exception {
        final long client = newClient();
        final Ticket ticket = ticket(client, "late night", "DONE", JAN);
        // 23:30 do dia 31 no fuso da aplicacao: em UTC (ou a oeste dele) o dia pode ser outro.
        final LocalDateTime local = LocalDateTime.of(2026, 1, 31, 23, 30);
        ticket.setClosedAt(local.atZone(ZoneId.systemDefault()).toInstant());
        tickets.save(ticket);
        final Map<String, Object> definition = countBy();
        definition.put("groupBy", List.of(group("closedAt", "DAY")));
        assertRows(client, definition, "[[\"2026-01-31\",1]]");

        final Map<String, Object> list = listing("closedAt");
        assertRows(client, list, "[[\"" + local.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")) + "\"]]");
    }

    @Test
    void aPieIsRunLikeTheOtherCharts() throws Exception {
        final long client = scenario();
        final Map<String, Object> definition = countBy("status");
        definition.put("output", "PIE");

        doPost(admin(client), "/reports/run", run(definition)).andExpect(status().isOk());
    }

    @Test
    void listingAndPeriod() throws Exception {
        final long client = scenario();
        final Map<String, Object> definition = listing("title", "openedAt", "workedHours", "late");
        final JsonNode result = rows(admin(client), definition);
        // Sem ordenacao, o mais recente primeiro.
        assertThat(result.get(0).get(0).asString()).isEqualTo("C");
        assertThat(result.get(2).toString()).startsWith("[\"A\",\"2026-01-10T09:00:00\",1.5");

        definition.put("sort", List.of(map("key", "title")));
        assertThat(rows(admin(client), definition).get(0).get(0).asString()).isEqualTo("A");

        final Map<String, Object> request = run(countBy());
        request.put("period", map("from", "2026-03-05", "to", "2026-03-05"));
        doPost(admin(client), "/reports/run", request).andExpect(jsonPath("$.rows[0][0]").value(1));
    }

    @Test
    void everyOperator() throws Exception {
        final long client = scenario();
        assertCount(client, 1, filter("status", "EQ", "DONE"));
        assertCount(client, 2, filter("status", "NE", "CANCELLED"));
        assertCount(client, 2, filter("category", "NE", "Software"), filter("status", "NE", "CANCELLED"));
        assertCount(client, 1, filter("category", "NE", "Hardware"));
        assertCount(client, 2, filter("status", "IN", "OPEN", "DONE"));
        assertCount(client, 1, filter("status", "NOT_IN", "OPEN", "DONE"));
        assertCount(client, 1, filter("cost", "GT", "10"));
        assertCount(client, 2, filter("cost", "GE", "10"));
        assertCount(client, 1, filter("cost", "LT", "30"));
        assertCount(client, 2, filter("cost", "LE", "30"));
        assertCount(client, 2, filter("cost", "BETWEEN", "10", "30"));
        assertCount(client, 1, filter("workedHours", "GT", "1.4"));
        assertCount(client, 2, filter("category", "CONTAINS", "ARDW"));
        assertCount(client, 0, filter("category", "CONTAINS", "%"));
        assertCount(client, 1, filter("cost", "IS_NULL"));
        assertCount(client, 2, filter("cost", "NOT_NULL"));
        assertCount(client, 1, filter("urgent", "EQ", "true"));
        assertCount(client, 1, filter("dueDate", "LT", "2026-03-01"));
        assertCount(client, 1, filter("openedAt", "EQ", "2026-03-05"));
        assertCount(client, 2, filter("openedAt", "BETWEEN", "2026-01-10", "2026-03-05"));
        assertCount(client, 1, filter("openedAt", "GT", "2026-03-05T15:30:00"));
    }

    @SafeVarargs
    private void assertCount(final long client, final int expected, final Map<String, Object>... filters)
            throws Exception {
        final Map<String, Object> definition = countBy();
        definition.put("filters", List.of(filters));
        assertThat(rows(admin(client), definition).get(0).get(0).asInt()).as(json(filters)).isEqualTo(expected);
    }

    @Test
    void rejectsWhatIsNotInTheCatalog() throws Exception {
        final String token = admin(newClient());
        final Map<String, Object> unknownSubject = countBy();
        unknownSubject.put("subject", "report_tickets");
        final Map<String, Object> numberWithGroup = countBy("status");
        numberWithGroup.put("output", "NUMBER");
        final Map<String, Object> badSort = countBy("status");
        badSort.put("sort", List.of(map("key", "1; DROP TABLE report_tickets")));
        final Map<String, Object> askEmpty = countBy();
        askEmpty.put("filters", List.of(map("field", "status", "operator", "EQ", "values", List.of(), "askOnRun", true)));

        for (final Map<String, Object> definition : List.of(unknownSubject, numberWithGroup, badSort, askEmpty,
                countBy("title"), countBy("client_id"), countBy("t.status"), countBy("status", "category", "urgent"),
                listing("secret"), withFilter(filter("t.title", "EQ", "x")),
                withFilter(filter("status", "GT", "OPEN")), withFilter(filter("status", "EQ", "open")),
                withFilter(filter("cost", "EQ", "1e999999999")), withFilter(filter("cost", "BETWEEN", "1")),
                withFilter(filter("openedAt", "EQ", "yesterday")), withFilter(filter("urgent", "EQ", "1")),
                withFilter(filter("status", "LIKE", "OPEN")), withValue(value("SUM", "status")),
                withValue(value("SUM", null)), withValue(value("MEDIAN", "cost"))))
            doPost(token, "/reports/run", run(definition)).andExpect(status().isBadRequest());

        doPost(token, "/reports/run", map("definition", countBy())).andExpect(status().isBadRequest());
        doPost(token, "/reports/run", map("definition", countBy(), "period", map("from", "2026-02-01", "to",
                "2026-01-01"))).andExpect(status().isBadRequest());
        doPost(token, "/reports/run", map("period", map("from", "2026-01-01", "to", "2026-01-01")))
                .andExpect(status().isBadRequest());
    }

    private static Map<String, Object> withFilter(final Map<String, Object> filter) {
        final Map<String, Object> definition = countBy();
        definition.put("filters", List.of(filter));
        return definition;
    }

    private static Map<String, Object> withValue(final Map<String, Object> value) {
        final Map<String, Object> definition = countBy();
        definition.put("values", List.of(value));
        return definition;
    }

    @Test
    void valuesNeverBecomeSql() throws Exception {
        final long client = scenario();
        final String attack = "' OR 1=1; DROP TABLE report_tickets; --";
        assertCount(client, 0, filter("title", "EQ", attack));
        assertCount(client, 0, filter("title", "CONTAINS", attack));
        assertCount(client, 0, filter("title", "IN", attack, ":clientId"));
        assertCount(client, 3);
    }

    @Test
    void clientsDoNotSeeEachOther() throws Exception {
        final long client = scenario();
        final long other = newClient();
        final TicketCategory foreign = category(other, "Secret");
        // Ligacoes e totais apontando para outro cliente nao trazem nada dele.
        final Ticket ticket = ticket(client, "D", "OPEN", JAN);
        ticket.setCategoryId(foreign.getId());
        tickets.save(ticket);
        work(other, ticket, 600);

        assertThat(rows(admin(client), countBy("category")).toString()).doesNotContain("Secret");
        final Map<String, Object> hours = countBy();
        hours.put("values", List.of(value("SUM", "workedHours")));
        assertRows(client, hours, "[[1.50]]");
        assertRows(other, countBy(), "[[0]]");
    }

    @Test
    void visibilityFollowsWhoRuns() throws Exception {
        final long client = newClient();
        ticket(client, "own", "OPEN", JAN).setOwnerId(1L);
        final Ticket mine = ticket(client, "mine", "OPEN", JAN);
        mine.setOwnerId(2L);
        tickets.save(mine);
        final Ticket team = ticket(client, "team", "OPEN", JAN);
        team.setDepartmentId(5L);
        tickets.save(team);

        assertRows(client, countBy(), "[[3]]");
        doPost(tokenOf(2L, client, "CLIENT_USER", "R", Map.of()), "/reports/run", run(countBy()))
                .andExpect(jsonPath("$.rows[0][0]").value(1));
        doPost(tokenOf(2L, client, "CLIENT_USER", "R", Map.of("managedDepartments", List.of(5))), "/reports/run",
                run(countBy())).andExpect(jsonPath("$.rows[0][0]").value(2));
    }

    @Test
    void permissionAndClientAreRequired() throws Exception {
        final long client = newClient();
        final Map<String, Object> request = run(countBy());
        for (final String token : List.of(tokenOf(2L, client, "CLIENT_USER", "CUD", Map.of()),
                token(2L, client, "USER"), token(3L, null, "ADMIN"),
                tokenOf(2L, client, "ADMIN", "CRUD", Map.of()))) {
            doGet(token, "/reports/catalog").andExpect(status().isForbidden());
            doPost(token, "/reports/run", request).andExpect(status().isForbidden());
            doPost(token, "/reports/run/csv", request).andExpect(status().isForbidden());
            doPost(token, "/reports/run/xlsx", request).andExpect(status().isForbidden());
        }
        doPost(token(3L, null, "CLIENT_ADMIN", Map.of("permissions", Map.of("TICKET_REPORTS", "R"))), "/reports/run",
                request).andExpect(status().isForbidden());
        doGet(null, "/reports/catalog").andExpect(status().isUnauthorized());
    }

    @SafeVarargs
    private static Map<String, Object> withHaving(final String group, final Map<String, Object> value,
            final Map<String, Object>... having) {
        final Map<String, Object> definition = countBy(group);
        definition.put("values", List.of(value));
        definition.put("having", List.of(having));
        return definition;
    }

    @Test
    void filtersByTheResult() throws Exception {
        final long client = scenario();
        final Map<String, Object> count = value("COUNT", null);
        final String hardware = "[[\"Hardware\",2]]";
        final String none = "[[null,1]]";
        assertRows(client, withHaving("category", count, having("COUNT", "GT", "1")), hardware);
        assertRows(client, withHaving("category", count, having("COUNT", "GE", "2")), hardware);
        assertRows(client, withHaving("category", count, having("COUNT", "EQ", "1")), none);
        assertRows(client, withHaving("category", count, having("COUNT", "NE", "2")), none);
        assertRows(client, withHaving("category", count, having("COUNT", "LT", "2")), none);
        assertRows(client, withHaving("category", count, having("COUNT", "LE", "1")), none);
        assertRows(client, withHaving("category", count, having("COUNT", "BETWEEN", "2", "3")), hardware);
        // Somam-se com "E", inclusive na mesma chave.
        assertRows(client, withHaving("category", count, having("COUNT", "GT", "0"), having("COUNT", "LT", "2")),
                none);
        assertRows(client, withHaving("category", count, having("COUNT", "GT", "2")), "[]");

        assertRows(client, withHaving("category", value("AVG", "cost"), having("AVG:cost", "EQ", "20")),
                "[[\"Hardware\",20.00]]");
        // Sem valor tambem e' "diferente".
        assertRows(client, withHaving("category", value("SUM", "cost"), having("SUM:cost", "NE", "40")),
                "[[null,null]]");
        assertRows(client, withHaving("category", value("MAX", "cost"), having("MAX:cost", "GT", "29")),
                "[[\"Hardware\",30.00]]");
        assertRows(client, withHaving("category", value("SUM", "workedHours"),
                having("SUM:workedHours", "BETWEEN", "1.5", "2")), "[[\"Hardware\",1.50]]");
        assertRows(client, withHaving("category", value("MIN", "dueDate"), having("MIN:dueDate", "LT", "2026-03-01")),
                "[[\"Hardware\",\"2026-02-01\"]]");
        assertRows(client, withHaving("category", value("MAX", "dueDate"),
                having("MAX:dueDate", "BETWEEN", "2026-04-01", "2026-04-30")), "[[\"Hardware\",\"2026-04-01\"]]");

        // Junto com o filtro de linhas, que vale antes de agrupar.
        final Map<String, Object> filtered = withHaving("category", count, having("COUNT", "GT", "1"));
        filtered.put("filters", List.of(filter("status", "EQ", "OPEN")));
        assertRows(client, filtered, "[]");
    }

    @Test
    void comparesWhatTheResultShows() throws Exception {
        final long client = newClient();
        for (final String cost : new String[] { "1", "1", "2" }) {
            final Ticket ticket = ticket(client, "T", "OPEN", JAN);
            ticket.setCost(new BigDecimal(cost));
            tickets.save(ticket);
        }
        // 1,333... aparece como 1.33.
        assertRows(client, withHaving("status", value("AVG", "cost"), having("AVG:cost", "EQ", "1.33")),
                "[[\"OPEN\",1.33]]");

        // Data e hora com fuso: no fuso da aplicacao, sem a fracao de segundo que o resultado nao mostra.
        final LocalDateTime closed = LocalDateTime.of(2026, 1, 31, 23, 30, 15);
        final Ticket done = ticket(client, "D", "DONE", JAN);
        done.setClosedAt(closed.plusNanos(123_456_000).atZone(ZoneId.systemDefault()).toInstant());
        tickets.save(done);
        final String expected = "[[\"DONE\",\"2026-01-31T23:30:15\"]]";
        final Map<String, Object> max = value("MAX", "closedAt");
        for (final Map<String, Object> condition : List.of(
                having("MAX:closedAt", "EQ", "2026-01-31T23:30:15"), having("MAX:closedAt", "EQ", "2026-01-31"),
                having("MAX:closedAt", "LE", "2026-01-31"),
                having("MAX:closedAt", "BETWEEN", "2026-01-31", "2026-01-31")))
            assertRows(client, withHaving("status", max, condition), expected);
        assertRows(client, withHaving("status", max, having("MAX:closedAt", "GT", "2026-01-31")), "[]");
    }

    @Test
    void resultFilterDoesNotCountOtherClients() throws Exception {
        final long client = newClient();
        final long other = newClient();
        final Ticket mine = ticket(client, "mine", "OPEN", JAN);
        work(client, mine, 60);
        work(other, mine, 600);
        ticket(other, "theirs", "OPEN", JAN);
        ticket(other, "theirs too", "OPEN", JAN);

        assertRows(client, withHaving("status", value("COUNT", null), having("COUNT", "GT", "1")), "[]");
        assertRows(client, withHaving("status", value("SUM", "workedHours"), having("SUM:workedHours", "GT", "1")),
                "[]");
        assertRows(other, withHaving("status", value("COUNT", null), having("COUNT", "GT", "1")),
                "[[\"OPEN\",2]]");
    }

    @Test
    void rejectsInvalidResultFilters() throws Exception {
        final String token = admin(newClient());
        final Map<String, Object> ok = having("COUNT", "GT", "1");
        final Map<String, Object> noGroup = countBy();
        noGroup.put("having", List.of(ok));
        final Map<String, Object> listing = listing("title");
        listing.put("having", List.of(ok));
        final Map<String, Object> asked = countBy("status");
        asked.put("having", List.of(map("key", "COUNT", "operator", "GT", "values", List.of(), "askOnRun", true)));
        final Map<String, Object> tooMany = countBy("status");
        tooMany.put("having", java.util.Collections.nCopies(11, ok));
        final Map<String, Object> count = value("COUNT", null);

        for (final Map<String, Object> definition : List.of(noGroup, listing, asked, tooMany,
                withHaving("status", count, having("SUM:cost", "GT", "1")),
                withHaving("status", count, having("COUNT(*) > 0 OR TRUE", "GT", "1")),
                withHaving("status", count, having("COUNT", "IN", "1")),
                withHaving("status", count, having("COUNT", "IS_NULL")),
                withHaving("status", count, having("COUNT", "LIKE", "1")),
                withHaving("status", count, having("COUNT", "GT", "1 OR 1=1")),
                withHaving("status", count, having("COUNT", "BETWEEN", "1")),
                withHaving("status", count, having("COUNT", "GT"))))
            doPost(token, "/reports/run", run(definition)).andExpect(status().isBadRequest());
        assertThat(body(doPost(token, "/reports/run", run(noGroup))).get("message").asString())
                .contains("result filters need grouping");
    }

    @Test
    void exportsFollowTheResultFilter() throws Exception {
        final long client = scenario();
        final Map<String, Object> definition = withHaving("category", value("COUNT", null),
                having("COUNT", "GT", "1"));
        assertThat(doPost(admin(client), "/reports/run/csv", run(definition)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("\uFEFFCategory,Count\r\nHardware,2\r\n");
        try (Workbook workbook = xlsx(client, definition)) {
            assertThat(workbook.getSheetAt(0).getLastRowNum()).isEqualTo(1);
        }
    }

    @Test
    void cutsAtTheRowLimit() throws Exception {
        final long client = newClient();
        jdbc.update("INSERT INTO report_tickets (client_id, active, created_at, title, status, owner_id, opened_at) "
                + "SELECT ?, TRUE, now(), 'n' || n, 'OPEN', 1, TIMESTAMP '2026-05-01 10:00' "
                + "FROM generate_series(1, 5001) n", client);
        final JsonNode result = body(doPost(admin(client), "/reports/run", run(listing("title")))
                .andExpect(status().isOk()));
        assertThat(result.get("rows").size()).isEqualTo(5000);
        assertThat(result.get("truncated").asBoolean()).isTrue();
        doPost(admin(client), "/reports/run/csv", run(listing("title")))
                .andExpect(header().string("X-Report-Truncated", "true"));
        try (Workbook workbook = xlsx(client, listing("title"))) {
            assertThat(workbook.getSheetAt(0).getLastRowNum()).isEqualTo(5000);
        }
    }

    @Test
    void xlsxHasTypedCellsAndNeverFormulas() throws Exception {
        final long client = newClient();
        final Ticket ticket = ticket(client, "=HYPERLINK(\"x\")", "DONE", JAN);
        ticket.setCost(new BigDecimal("-5"));
        ticket.setUrgent(false);
        tickets.save(ticket);
        ticket(client, "plain", "OPEN", JAN.minusDays(1));

        try (Workbook workbook = xlsx(client, listing("title", "status", "cost", "urgent", "openedAt"))) {
            final Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Status");
            final org.apache.poi.ss.usermodel.Row row = sheet.getRow(1);
            assertThat(row.getCell(0).getCellType()).isEqualTo(CellType.STRING);
            assertThat(row.getCell(0).getStringCellValue()).isEqualTo("=HYPERLINK(\"x\")");
            assertThat(row.getCell(0).getCellStyle().getQuotePrefixed()).isTrue();
            assertThat(row.getCell(1).getStringCellValue()).isEqualTo("Done");
            assertThat(row.getCell(2).getNumericCellValue()).isEqualTo(-5.0);
            assertThat(row.getCell(3).getStringCellValue()).isEqualTo("No");
            assertThat(DateUtil.isCellDateFormatted(row.getCell(4))).isTrue();
            assertThat(row.getCell(4).getLocalDateTimeCellValue()).isEqualTo(JAN);
            // Sem valor: celula vazia.
            assertThat(sheet.getRow(2).getCell(2)).isNull();
        }

        final Map<String, Object> byMonth = countBy();
        byMonth.put("groupBy", List.of(group("openedAt", "MONTH")));
        final Map<String, Object> byYear = countBy();
        byYear.put("groupBy", List.of(group("openedAt", "YEAR")));
        try (Workbook months = xlsx(client, byMonth); Workbook years = xlsx(client, byYear)) {
            final org.apache.poi.ss.usermodel.Row month = months.getSheetAt(0).getRow(1);
            assertThat(month.getCell(0).getLocalDateTimeCellValue().toLocalDate())
                    .isEqualTo(JAN.toLocalDate().withDayOfMonth(1));
            assertThat(month.getCell(1).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(years.getSheetAt(0).getRow(1).getCell(0).getNumericCellValue()).isEqualTo(JAN.getYear());
        }
    }

    private Workbook xlsx(final long client, final Map<String, Object> definition) throws Exception {
        final byte[] file = doPost(admin(client), "/reports/run/xlsx", run(definition)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        return new XSSFWorkbook(new ByteArrayInputStream(file));
    }

    @Test
    void csvNeutralizesFormulas() throws Exception {
        final long client = newClient();
        final Ticket ticket = ticket(client, "=HYPERLINK(\"x\")", "DONE", JAN);
        ticket.setCost(new BigDecimal("-5"));
        tickets.save(ticket);
        ticket(client, "@cmd, with comma", "OPEN", JAN.minusDays(1));
        ticket(client, "+1", "OPEN", JAN.minusDays(2));
        ticket(client, "-2+3", "OPEN", JAN.minusDays(3));

        final String csv = doPost(admin(client), "/reports/run/csv", run(listing("title", "status", "cost")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(csv).isEqualTo("\uFEFFTitle,Status,Cost\r\n\"'=HYPERLINK(\"\"x\"\")\",Done,-5.00\r\n"
                + "\"'@cmd, with comma\",Open,\r\n\"'+1\",Open,\r\n\"'-2+3\",Open,\r\n");
    }
}
