package br.com.guilherme.javabase.security;

import java.util.regex.Pattern;
import java.util.Set;

import br.com.guilherme.javabase.controller.ControllerMethodsCore;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.exception.UnauthorizedException;
import br.com.guilherme.javabase.util.SecurityUtils;

/**
 * {@link AccessGuard} padrao: a regra por papel do {@link RoleAccessGuard} e, quando o controller informa o
 * recurso ({@code getResourceCode()}), tambem a permissao de API no token para os papeis limitados por perfil
 * ({@link ProfileRoles}): GET e GETALL pedem {@code READ_<recurso>}; POST, {@code CREATE_}; UPDATE e DELETE,
 * o proprio nome. Controller sem recurso (ou com um rotulo fora do
 * formato, como {@code "service-desk"}) continua so' com a regra por papel.
 */
public class PermissionAccessGuard extends RoleAccessGuard {

    // FLOW_SETTINGS e' recurso com permissao; "service-desk" e' so' o rotulo de um controller sem ela.
    private static final Pattern PERMISSION_RESOURCE = Pattern.compile("[A-Z]+(_[A-Z]+)*");

    @Override
    public void checkAccess(final String resourceCode, final ControllerMethodsCore operation,
            final Set<String> allowedRoles) {
        super.checkAccess(resourceCode, operation, allowedRoles);
        if (resourceCode == null || !PERMISSION_RESOURCE.matcher(resourceCode).matches()
                || !ProfileRoles.isLimited(SecurityUtils.getLoggedUserRole()))
            return;

        final String verb = switch (operation) {
        case GET, GETALL -> "READ";
        case POST -> "CREATE";
        case UPDATE -> "UPDATE";
        case DELETE -> "DELETE";
        };
        if (!ProfileRoles.hasPermission(verb + "_" + resourceCode))
            throw new UnauthorizedException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INSUFFICIENT_ROLE);
    }
}
