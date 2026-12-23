package br.com.guilherme.javabase.security;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Permissoes de API ({@code VERBO_RECURSO}: {@code READ_USER}, {@code CREATE_CALENDAR_EVENT}; e
 * {@code READ_RECURSO_OPTIONS} para os dropdowns) e a forma curta em que vao na claim {@code permissions} do access
 * token, porque ele vai no header de toda requisicao: uma entrada por recurso com uma letra por verbo
 * ({@code C} create, {@code R} read, {@code U} update, {@code D} delete, {@code O} read options):
 * {@code { "USER": "CRUD", "DEPARTMENT": "O" }}. Quem emite usa {@link #group}; o filtro, {@link #expand}.
 */
public final class ApiPermissions {

    /** Claim do access token com as permissoes agrupadas por recurso. */
    public static final String CLAIM = "permissions";

    private static final String READ = "READ_";
    private static final String OPTIONS = "_OPTIONS";
    // A ordem das letras na claim.
    private static final String LETTERS = "CRUDO";

    private ApiPermissions() {
    }

    public static Map<String, String> group(final Collection<String> permissions) {
        final Map<String, Set<Character>> byResource = new TreeMap<>();
        for (final String permission : permissions) {
            final int separator = permission.indexOf('_');
            if (separator < 1 || separator == permission.length() - 1)
                throw new IllegalArgumentException("Permissao fora do formato VERBO_RECURSO: " + permission);

            final boolean options = permission.startsWith(READ) && permission.endsWith(OPTIONS)
                    && permission.length() > READ.length() + OPTIONS.length();
            final char letter = options ? 'O' : letter(permission.substring(0, separator), permission);
            final String resource = options
                    ? permission.substring(READ.length(), permission.length() - OPTIONS.length())
                    : permission.substring(separator + 1);
            byResource.computeIfAbsent(resource, key -> new LinkedHashSet<>()).add(letter);
        }
        final Map<String, String> grouped = new TreeMap<>();
        byResource.forEach((resource, letters) -> {
            final StringBuilder value = new StringBuilder();
            for (final char letter : LETTERS.toCharArray())
                if (letters.contains(letter))
                    value.append(letter);
            grouped.put(resource, value.toString());
        });
        return grouped;
    }

    private static char letter(final String verb, final String permission) {
        return switch (verb) {
        case "CREATE" -> 'C';
        case "READ" -> 'R';
        case "UPDATE" -> 'U';
        case "DELETE" -> 'D';
        default -> throw new IllegalArgumentException("Verbo desconhecido na permissao: " + permission);
        };
    }

    /** Desfaz {@link #group} a partir do valor da claim; o que nao tiver o formato esperado e' ignorado. */
    public static Set<String> expand(final Object claim) {
        if (!(claim instanceof final Map<?, ?> grouped))
            return Set.of();
        final Set<String> permissions = new LinkedHashSet<>();
        grouped.forEach((resource, letters) -> {
            if (!(letters instanceof final String value))
                return;
            for (final char letter : value.toCharArray()) {
                switch (letter) {
                case 'C' -> permissions.add("CREATE_" + resource);
                case 'R' -> permissions.add(READ + resource);
                case 'U' -> permissions.add("UPDATE_" + resource);
                case 'D' -> permissions.add("DELETE_" + resource);
                case 'O' -> permissions.add(READ + resource + OPTIONS);
                default -> {
                    // letra desconhecida: nao concede nada
                }
                }
            }
        });
        return permissions;
    }
}
