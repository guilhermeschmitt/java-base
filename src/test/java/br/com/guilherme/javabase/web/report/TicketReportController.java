package br.com.guilherme.javabase.web.report;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.report.BaseReportController;
import br.com.guilherme.javabase.report.ReportService;

@RestController
@RequestMapping("/reports")
public class TicketReportController extends BaseReportController {

    public TicketReportController(final ReportService reportService, final SavedReportService savedService) {
        super(reportService, savedService);
    }

    @Override
    protected String getResourceCode() {
        return "TICKET_REPORTS";
    }
}
