package br.com.guilherme.javabase.report;

import java.time.LocalDate;
import java.util.List;

import br.com.guilherme.javabase.report.ReportDefinition.Aggregation;
import br.com.guilherme.javabase.report.ReportDefinition.Granularity;
import jakarta.validation.constraints.NotNull;

/** Corpos da API de relatorios (ver o contrato no CLAUDE.md). */
public final class ReportDtos {

    private ReportDtos() {
    }

    public record Catalog(List<Subject> subjects, boolean canPublish, int maxRows) {
    }

    public record Subject(String key, String label, String periodField, List<Field> fields) {
    }

    public record Field(String key, String label, ReportFieldType type, boolean groupable, boolean filterable,
            List<Aggregation> aggregations, List<ReportField.Option> options, ReportUnit unit) {
    }

    public record RunRequest(@NotNull ReportDefinition definition, Period period) {
    }

    /** Pontas inclusivas. */
    public record Period(LocalDate from, LocalDate to) {
    }

    public record Result(List<Column> columns, List<List<Object>> rows, boolean truncated) {
    }

    public record Column(String key, String label, ReportFieldType type, Role role, Granularity granularity,
            ReportUnit unit) {
    }

    public enum Role {
        GROUP, VALUE, DETAIL
    }
}
