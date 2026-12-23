package br.com.guilherme.javabase.security;

import java.util.Set;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Os papeis cujo acesso vem das permissoes do token (perfil do CLIENT_USER; plano do cliente para o CLIENT_ADMIN).
 * Os demais (ADMIN, USER) seguem so' as regras por papel.
 */
public final class ProfileRoles {

    private static final Set<String> LIMITED = Set.of("CLIENT_ADMIN", "CLIENT_USER");

    private ProfileRoles() {
    }

    public static boolean isLimited(final String role) {
        return role != null && LIMITED.contains(role);
    }

    /** Se o usuario da requisicao atual tem a permissao de API no token. */
    static boolean hasPermission(final String permission) {
        final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> permission.equals(authority.getAuthority()));
    }
}
