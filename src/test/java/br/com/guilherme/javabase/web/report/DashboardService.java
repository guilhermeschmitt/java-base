package br.com.guilherme.javabase.web.report;

import org.springframework.stereotype.Service;

import br.com.guilherme.javabase.report.BaseDashboardService;

@Service
public class DashboardService extends BaseDashboardService<Dashboard> {

    public DashboardService(final SavedReportService reports, final DashboardRepository repository) {
        super(reports, repository, new SavedReportService.Team());
    }

    @Override
    protected Dashboard newDashboard() {
        return new Dashboard();
    }
}
