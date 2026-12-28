package br.com.guilherme.javabase.report;

import java.util.List;
import java.util.Map;

/** Consulta pronta: o SQL (parametros nomeados), os valores e as colunas na ordem do SELECT. */
record ReportSql(String sql, Map<String, Object> params, List<ReportDtos.Column> columns) {
}
