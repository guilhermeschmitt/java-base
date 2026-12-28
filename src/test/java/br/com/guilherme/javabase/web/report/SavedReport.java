package br.com.guilherme.javabase.web.report;

import br.com.guilherme.javabase.report.BaseSavedReport;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "saved_reports")
public class SavedReport extends BaseSavedReport {
}
