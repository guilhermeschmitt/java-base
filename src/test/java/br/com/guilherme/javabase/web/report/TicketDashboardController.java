package br.com.guilherme.javabase.web.report;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.report.BaseDashboardController;

@RestController
@RequestMapping("/dashboards")
public class TicketDashboardController extends BaseDashboardController {

    public TicketDashboardController(final DashboardService service) {
        super(service);
    }

    @Override
    protected String getResourceCode() {
        return "TICKET_REPORTS";
    }
}
