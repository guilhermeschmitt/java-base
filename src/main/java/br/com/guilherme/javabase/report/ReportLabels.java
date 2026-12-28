package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Distingue registros diferentes com o mesmo texto num resultado agrupado e tira as colunas internas. Sem isto as
 * linhas saem iguais, e quem junta pelo texto (o grafico) perde valores. Puro.
 */
final class ReportLabels {

    private ReportLabels() {
    }

    static List<List<Object>> distinguish(final List<List<Object>> rows, final ReportSql query) {
        final List<List<Object>> result = new ArrayList<>(rows.size());
        for (final List<Object> row : rows)
            result.add(new ArrayList<>(row.subList(0, query.columns().size())));
        for (final ReportSql.Identity identity : query.identities()) {
            // Texto -> (id -> complemento) dos registros que o usam.
            final Map<Object, Map<Object, Object>> records = new HashMap<>();
            for (final List<Object> row : rows) {
                if (row.get(identity.column()) != null)
                    records.computeIfAbsent(row.get(identity.column()), text -> new HashMap<>())
                            .put(row.get(identity.key()), identity.hint() < 0 ? null : row.get(identity.hint()));
            }
            for (int i = 0; i < rows.size(); i++) {
                final List<Object> row = rows.get(i);
                final Object text = row.get(identity.column());
                final Map<Object, Object> same = text == null ? Map.of() : records.get(text);
                if (same.size() > 1)
                    result.get(i).set(identity.column(), text + " (" + suffix(row.get(identity.key()), same) + ")");
            }
        }
        return result;
    }

    // O complemento so' serve se existir e for diferente dos outros de mesmo texto.
    private static String suffix(final Object id, final Map<Object, Object> same) {
        final Object hint = same.get(id);
        if (hint == null || hint.toString().isBlank()
                || same.values().stream().filter(other -> Objects.equals(other, hint)).count() > 1)
            return "#" + id;
        return hint.toString();
    }
}
