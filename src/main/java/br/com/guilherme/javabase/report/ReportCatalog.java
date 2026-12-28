package br.com.guilherme.javabase.report;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * O que um projeto oferece nos relatorios: os assuntos e os relatorios padrao. O projeto declara um bean deste
 * tipo, e e' ele que liga o motor de relatorios; um catalogo com erro derruba a inicializacao.
 */
public final class ReportCatalog {

    private final Map<String, ReportSubject> subjects = new LinkedHashMap<>();
    private final Map<String, StandardReport> standards = new LinkedHashMap<>();

    public ReportCatalog(final List<ReportSubject> subjectList, final List<StandardReport> standardList) {
        for (final ReportSubject subject : subjectList)
            if (subjects.put(subject.key(), subject) != null)
                throw new IllegalStateException("Duplicate subject " + subject.key());
        for (final StandardReport report : standardList) {
            if (standards.put(report.key(), report) != null)
                throw new IllegalStateException("Duplicate standard report " + report.key());
            final List<String> errors = ReportDefinitionValidator.errors(this, report.definition(), false);
            if (!errors.isEmpty())
                throw new IllegalStateException("Invalid standard report " + report.key() + ": "
                        + errors.stream().collect(Collectors.joining("; ")));
        }
    }

    public ReportCatalog(final List<ReportSubject> subjectList) {
        this(subjectList, List.of());
    }

    public List<ReportSubject> subjects() {
        return List.copyOf(subjects.values());
    }

    /** O assunto, ou null se a chave nao existe. */
    public ReportSubject subject(final String key) {
        return key == null ? null : subjects.get(key);
    }

    public List<StandardReport> standards() {
        return List.copyOf(standards.values());
    }

    public StandardReport standard(final String key) {
        return standards.get(key);
    }
}
