package br.com.guilherme.javabase.web.report;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;

/** Cada teste usa um cliente novo: o banco nao e' limpo. */
abstract class ReportTestSupport extends IntegrationTest {

    private static final AtomicLong CLIENTS = new AtomicLong(900_000);

    @Autowired
    protected TicketRepository tickets;
    @Autowired
    protected TicketCategoryRepository categories;
    @Autowired
    protected TicketWorkRepository works;

    static long newClient() {
        return CLIENTS.incrementAndGet();
    }

    protected String admin(final long client) {
        return tokenOf(1L, client, "CLIENT_ADMIN", "CRUD", Map.of());
    }

    protected String tokenOf(final long user, final long client, final String role, final String letters,
            final Map<String, ?> extra) {
        final Map<String, Object> claims = new LinkedHashMap<>(extra);
        claims.put("permissions", Map.of("TICKET_REPORTS", letters));
        return token(user, client, role, claims);
    }

    protected TicketCategory category(final long client, final String name) {
        final TicketCategory category = new TicketCategory();
        category.setClientId(client);
        category.setName(name);
        return categories.save(category);
    }

    protected Ticket ticket(final long client, final String title, final String status, final LocalDateTime openedAt) {
        final Ticket ticket = new Ticket();
        ticket.setClientId(client);
        ticket.setTitle(title);
        ticket.setStatus(status);
        ticket.setOpenedAt(openedAt);
        ticket.setOwnerId(1L);
        return tickets.save(ticket);
    }

    protected void work(final long client, final Ticket ticket, final int minutes) {
        final TicketWork work = new TicketWork();
        work.setClientId(client);
        work.setTicketId(ticket.getId());
        work.setMinutes(minutes);
        works.save(work);
    }

    // Corpos como o front os manda (JSON solto, para poder mandar lixo).

    protected static Map<String, Object> map(final Object... pairs) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2)
            map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    protected static Map<String, Object> group(final String field, final String granularity) {
        return map("field", field, "granularity", granularity);
    }

    protected static Map<String, Object> value(final String aggregation, final String field) {
        return map("aggregation", aggregation, "field", field);
    }

    protected static Map<String, Object> filter(final String field, final String operator, final String... values) {
        return map("field", field, "operator", operator, "values", Arrays.asList(values));
    }

    protected static Map<String, Object> having(final String key, final String operator, final String... values) {
        return map("key", key, "operator", operator, "values", Arrays.asList(values));
    }

    /** Contagem simples, para o teste alterar o que interessa. */
    protected static Map<String, Object> countBy(final String... groups) {
        final List<Map<String, Object>> groupBy = new ArrayList<>();
        for (final String group : groups)
            groupBy.add(map("field", group));
        return map("subject", "tickets", "groupBy", groupBy, "values", List.of(value("COUNT", null)), "output",
                "TABLE");
    }

    protected static Map<String, Object> listing(final String... columns) {
        return map("subject", "tickets", "columns", List.of(columns), "output", "TABLE");
    }

    protected static Map<String, Object> run(final Map<String, Object> definition) {
        return map("definition", definition, "period", map("from", "2026-01-01", "to", "2026-12-31"));
    }
}
