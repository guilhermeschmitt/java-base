package br.com.guilherme.javabase.security;

import java.util.Arrays;

import br.com.guilherme.javabase.util.SecurityUtils;

/**
 * Bean {@code permissions}, para os endpoints fora do CRUD generico:
 * {@code @PreAuthorize("@permissions.has('READ_DEPARTMENT_OPTIONS')")}. Os papeis limitados por perfil
 * ({@link ProfileRoles}) precisam da permissao no token; os outros so' passam se forem informados:
 * {@code @permissions.has('READ_X_OPTIONS', 'USER')}. Fechado por padrao.
 */
public class PermissionCheck {

    public boolean has(final String permission, final String... otherRoles) {
        final String role = SecurityUtils.getLoggedUserRole();
        if (ProfileRoles.isLimited(role))
            return ProfileRoles.hasPermission(permission);
        return role != null && Arrays.asList(otherRoles).contains(role);
    }
}
