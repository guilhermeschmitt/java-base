package br.com.guilherme.javabase.web.report;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.guilherme.javabase.report.ReportCatalog;
import br.com.guilherme.javabase.report.ReportDefinition;
import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.DefaultPeriod;
import br.com.guilherme.javabase.report.ReportDefinition.Output;
import br.com.guilherme.javabase.report.ReportDefinition.Value;
import br.com.guilherme.javabase.report.ReportField;
import br.com.guilherme.javabase.report.ReportSubject;
import br.com.guilherme.javabase.report.ReportUnit;
import br.com.guilherme.javabase.report.StandardReport;

/** Catalogo de exemplo, como um projeto consumidor o declararia. */
@Configuration
public class ReportTestCatalog {

    @Bean
    ReportCatalog reportCatalog() {
        final ReportSubject tickets = ReportSubject.builder("tickets", "Tickets", "report_tickets", "t")
                .join("report_categories", "c", "t.category_id")
                .totals("w", "SELECT ticket_id, SUM(minutes) AS minutes FROM report_work "
                        + "WHERE client_id = :clientId AND active = TRUE GROUP BY ticket_id", "ticket_id", "t.id")
                .field(ReportField.text("title", "Title", "t.title").filterable())
                .field(ReportField.enumeration("status", "Status", "t.status").option("OPEN", "Open")
                        .option("DONE", "Done").option("CANCELLED", "Cancelled").groupable().filterable()
                        .aggregations(Aggregation.COUNT))
                .field(ReportField.text("category", "Category", "c.name").groupable().filterable()
                        .groupedBy("c.id"))
                .field(ReportField.number("cost", "Cost", "t.cost").filterable()
                        .aggregations(Aggregation.values()))
                .field(ReportField.number("workedHours", "Worked hours", "COALESCE(w.minutes, 0) / 60.0")
                        .filterable().aggregations(Aggregation.SUM, Aggregation.AVG).unit(ReportUnit.HOURS))
                .field(ReportField.bool("urgent", "Urgent", "t.urgent").groupable().filterable())
                .field(ReportField.bool("late", "Late", "t.due_date < :today AND t.closed_at IS NULL")
                        .groupable().filterable())
                .field(ReportField.date("dueDate", "Due date", "t.due_date").groupable().filterable()
                        .aggregations(Aggregation.MIN, Aggregation.MAX))
                .field(ReportField.dateTime("openedAt", "Opened at", "t.opened_at").groupable().filterable())
                .field(ReportField.dateTime("closedAt", "Closed at", "t.closed_at").zoned().groupable().filterable()
                        .aggregations(Aggregation.MAX))
                .period("openedAt")
                .visibility(user -> {
                    if (user.managesAll())
                        return "TRUE";
                    final String own = "t.owner_id = :userId";
                    return user.manager() ? "(" + own + " OR t.department_id IN (:managedDepartmentIds))" : own;
                })
                .build();

        final ReportSubject slow = ReportSubject.builder("slow", "Slow", "report_categories", "s")
                .field(ReportField.text("sleep", "Sleep", "CAST(pg_sleep(3) AS text)"))
                .field(ReportField.date("day", "Day", "CAST(s.created_at AS date)"))
                .period("day")
                .visibility(user -> "TRUE")
                .build();

        final ReportDefinition byStatus = new ReportDefinition("tickets",
                List.of(new ReportDefinition.Group("status")), List.of(new Value(Aggregation.COUNT, null)), null, null,
                null, Output.BAR, DefaultPeriod.LAST_3_MONTHS);

        return new ReportCatalog(List.of(tickets, slow),
                List.of(new StandardReport("tickets-by-status", "Tickets by status", "Count per status", byStatus)));
    }
}
