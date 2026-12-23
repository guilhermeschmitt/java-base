package br.com.guilherme.javabase.criteria;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;

import org.springframework.data.domain.Pageable;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;

/**
 * Aplica o {@link Searchable} da entidade. O CRUD generico ja' chama; um endpoint proprio que receba
 * {@code Pageable} do cliente chama {@link #checkSort}.
 */
public final class SearchableFields {

    private static final Set<String> ALWAYS_ALLOWED = Set.of("id", "active");

    private SearchableFields() {
    }

    /** 400 se {@code field} (o seletor como o cliente enviou) nao pode ser filtrado nem ordenado. */
    public static void check(final Class<?> entity, final String field) {
        // Em qualquer trecho do caminho e sem diferenciar caixa: a ordenacao do Spring Data aceita "Password".
        if (field.toLowerCase(Locale.ROOT).contains("password") || !isListed(entity, field))
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_FIELD_NOT_ALLOWED, field);
    }

    public static void checkSort(final Class<?> entity, final Pageable page) {
        page.getSort().forEach(order -> check(entity, order.getProperty()));
    }

    private static boolean isListed(final Class<?> entity, final String field) {
        final Searchable searchable = entity.getAnnotation(Searchable.class);
        return ALWAYS_ALLOWED.contains(field)
                || searchable != null && Arrays.asList(searchable.value()).contains(field);
    }
}
