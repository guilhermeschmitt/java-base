package br.com.guilherme.javabase.report;

/** Relatorio pronto, declarado no codigo: nao e' editado nem excluido, mas pode ser clonado. */
public record StandardReport(String key, String name, String description, ReportDefinition definition) {
}
