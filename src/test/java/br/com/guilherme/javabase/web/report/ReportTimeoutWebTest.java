package br.com.guilherme.javabase.web.report;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "app.reports.timeout=1s")
class ReportTimeoutWebTest extends ReportTestSupport {

    @Test
    void slowReportIsCancelled() throws Exception {
        final long client = newClient();
        category(client, "slow");
        final String today = LocalDate.now().toString();
        final Map<String, Object> definition = map("subject", "slow", "columns", List.of("sleep"), "output", "TABLE");
        doPost(admin(client), "/reports/run",
                map("definition", definition, "period", map("from", today, "to", today)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The report took too long; narrow the period or the filters"));
    }
}
