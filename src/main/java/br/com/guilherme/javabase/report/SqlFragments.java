package br.com.guilherme.javabase.report;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rede de seguranca para o SQL escrito pelo projeto: o filtro automatico de cliente nao vale em SQL nativo, entao
 * todo trecho precisa de um {@code client_id = :clientId} para cada tabela que abre com FROM/JOIN. E' uma
 * contagem, nao um parser: nao substitui o teste de isolamento de cada assunto.
 */
final class SqlFragments {

    private static final Pattern LITERAL = Pattern.compile("'[^']*'");
    // Os usos de FROM que nao abrem tabela.
    private static final Pattern NOT_A_TABLE = Pattern.compile("(?i)(extract\\s*\\(\\s*\\w+\\s+|distinct\\s+)from\\b");
    private static final Pattern TABLE = Pattern.compile("(?i)\\b(from|join)\\s+[a-z_\"]");
    private static final Pattern TENANT = Pattern.compile("(?i)\\bclient_id\\s*=\\s*:clientId\\b");

    private SqlFragments() {
    }

    static String requireTenantFilter(final String sql) {
        final String code = NOT_A_TABLE.matcher(LITERAL.matcher(sql).replaceAll("''")).replaceAll("$1");
        if (count(TABLE, code) > count(TENANT, code))
            throw new IllegalStateException("Every table needs client_id = :clientId: " + sql);
        return sql;
    }

    private static int count(final Pattern pattern, final String text) {
        final Matcher matcher = pattern.matcher(text);
        int total = 0;
        while (matcher.find())
            total++;
        return total;
    }
}
