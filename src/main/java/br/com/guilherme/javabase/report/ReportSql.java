package br.com.guilherme.javabase.report;

import java.util.List;
import java.util.Map;

/**
 * Consulta pronta: o SQL (parametros nomeados), os valores e as colunas na ordem do SELECT. Depois delas o SELECT
 * traz as colunas internas das {@code identities}, que nao vao na resposta.
 */
record ReportSql(String sql, Map<String, Object> params, List<ReportDtos.Column> columns, List<Identity> identities) {

    /** Posicoes (base 0) na linha: o texto, o id do registro e o complemento (-1 sem complemento). */
    record Identity(int column, int key, int hint) {
    }

    /** Quantas colunas o SELECT traz. */
    int width() {
        return columns.size() + identities.stream().mapToInt(identity -> identity.hint() < 0 ? 1 : 2).sum();
    }
}
