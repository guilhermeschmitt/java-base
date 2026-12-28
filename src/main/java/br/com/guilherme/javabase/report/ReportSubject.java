package br.com.guilherme.javabase.report;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Assunto de relatorio: uma linha por registro da tabela principal. Ligacoes sao sempre "muitos para um"
 * ({@link Builder#join}) ou um total agregado por chave ({@link Builder#totals}), para nao repetir linhas. O
 * {@code client_id} das tabelas principal e ligadas e' acrescentado pela biblioteca; nas subconsultas escritas a
 * mao (totais, campos, visibilidade) ele e' conferido pelo {@link SqlFragments}.
 */
public final class ReportSubject {

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9_]*");
    private static final Pattern KEY = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    private final String key;
    private final String label;
    private final String alias;
    private final String from;
    private final String where;
    private final ReportField period;
    private final Function<ReportUser, String> visibility;
    private final Map<String, ReportField> fields;
    private final List<ReportField> fieldOrder;

    private ReportSubject(final Builder builder) {
        key = builder.key;
        label = builder.label;
        alias = builder.alias;
        from = builder.from.toString();
        final List<String> conditions = new ArrayList<>();
        conditions.add(alias + ".client_id = :clientId");
        if (builder.activeOnly)
            conditions.add(alias + ".active = TRUE");
        conditions.addAll(builder.conditions);
        where = String.join(" AND ", conditions);
        fields = Map.copyOf(builder.fields);
        fieldOrder = List.copyOf(builder.fields.values());
        period = builder.fields.get(builder.period);
        visibility = builder.visibility;
        if (period == null || !period.type().isDate())
            throw new IllegalStateException("Subject " + key + " needs a date field as period");
        if (visibility == null)
            throw new IllegalStateException("Subject " + key + " needs a visibility rule");
    }

    /**
     * @param key   chave estavel (vai nas definicoes salvas).
     * @param table tabela principal; precisa de {@code id}, {@code client_id} e, por padrao, {@code active}.
     */
    public static Builder builder(final String key, final String label, final String table, final String alias) {
        return new Builder(key, label, table, alias);
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    /** Campos na ordem da declaracao. */
    public List<ReportField> fields() {
        return fieldOrder;
    }

    /** O campo, ou null se a chave nao existe. */
    public ReportField field(final String fieldKey) {
        return fieldKey == null ? null : fields.get(fieldKey);
    }

    public ReportField period() {
        return period;
    }

    String alias() {
        return alias;
    }

    String from() {
        return from;
    }

    String where() {
        return where;
    }

    /** Condicao SQL do que quem pede enxerga ({@code TRUE} = tudo do cliente). */
    String visibility(final ReportUser user) {
        final String condition = visibility.apply(user);
        if (condition == null || condition.isBlank())
            throw new IllegalStateException("Empty visibility rule in subject " + key);
        return SqlFragments.requireTenantFilter(condition);
    }

    public static final class Builder {

        private final String key;
        private final String label;
        private final String alias;
        private final StringBuilder from = new StringBuilder();
        private final List<String> conditions = new ArrayList<>();
        private final Map<String, ReportField> fields = new LinkedHashMap<>();
        private final List<String> aliases = new ArrayList<>();
        private boolean activeOnly = true;
        private String period;
        private Function<ReportUser, String> visibility;

        private Builder(final String key, final String label, final String table, final String alias) {
            this.key = requireKey(key);
            this.label = label;
            this.alias = newAlias(alias);
            from.append(requireName(table)).append(' ').append(alias);
        }

        /**
         * Ligacao "muitos para um": {@code LEFT JOIN table alias ON alias.id = <foreignKey>}, ja' com o
         * {@code client_id}. A tabela precisa de {@code id} e {@code client_id}; registro inativo continua valendo.
         */
        public Builder join(final String table, final String joinAlias, final String foreignKey) {
            SqlFragments.requireTenantFilter(foreignKey);
            newAlias(joinAlias);
            from.append(" LEFT JOIN ").append(requireName(table)).append(' ').append(joinAlias).append(" ON ")
                    .append(joinAlias).append(".id = ").append(foreignKey).append(" AND ").append(joinAlias)
                    .append(".client_id = :clientId");
            return this;
        }

        /**
         * Totais de filhos: {@code LEFT JOIN (select) alias ON alias.<keyColumn> = <foreignKey>}. O {@code select}
         * agrupa por {@code keyColumn} e filtra {@code client_id = :clientId} em cada tabela.
         */
        public Builder totals(final String joinAlias, final String select, final String keyColumn,
                final String foreignKey) {
            if (!select.toLowerCase(java.util.Locale.ROOT).contains("group by"))
                throw new IllegalStateException("Totals " + joinAlias + " must have GROUP BY");
            SqlFragments.requireTenantFilter(select);
            SqlFragments.requireTenantFilter(foreignKey);
            newAlias(joinAlias);
            from.append(" LEFT JOIN (").append(select).append(") ").append(joinAlias).append(" ON ")
                    .append(joinAlias).append('.').append(requireName(keyColumn)).append(" = ").append(foreignKey);
            return this;
        }

        /** Condicao fixa do assunto (ex.: so' trechos encerrados). */
        public Builder where(final String condition) {
            conditions.add("(" + SqlFragments.requireTenantFilter(condition) + ")");
            return this;
        }

        /** Nao filtra {@code active = TRUE} na tabela principal. */
        public Builder includeInactive() {
            activeOnly = false;
            return this;
        }

        public Builder field(final ReportField field) {
            requireKey(field.key());
            SqlFragments.requireTenantFilter(field.expression());
            if (field.groupKey() != null)
                SqlFragments.requireTenantFilter(field.groupKey());
            if (field.groupHint() != null)
                SqlFragments.requireTenantFilter(field.groupHint());
            if (fields.put(field.key(), field) != null)
                throw new IllegalStateException("Duplicate field " + field.key() + " in subject " + key);
            return this;
        }

        /** Campo de data do periodo (obrigatorio em toda execucao). */
        public Builder period(final String fieldKey) {
            period = fieldKey;
            return this;
        }

        /** Obrigatoria: condicao SQL do que quem pede enxerga ({@code "TRUE"} = tudo do cliente). */
        public Builder visibility(final Function<ReportUser, String> rule) {
            visibility = rule;
            return this;
        }

        public ReportSubject build() {
            return new ReportSubject(this);
        }

        private String newAlias(final String value) {
            requireName(value);
            if (aliases.contains(value))
                throw new IllegalStateException("Duplicate alias " + value);
            aliases.add(value);
            return value;
        }

        private static String requireName(final String value) {
            if (value == null || !NAME.matcher(value).matches())
                throw new IllegalStateException("Invalid SQL name: " + value);
            return value;
        }

        private static String requireKey(final String value) {
            if (value == null || !KEY.matcher(value).matches())
                throw new IllegalStateException("Invalid key: " + value);
            return value;
        }
    }
}
