package br.com.guilherme.javabase.web.report;

import br.com.guilherme.javabase.report.BaseDashboard;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "dashboards")
public class Dashboard extends BaseDashboard {
}
