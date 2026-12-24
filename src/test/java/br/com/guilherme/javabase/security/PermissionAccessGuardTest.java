package br.com.guilherme.javabase.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import br.com.guilherme.javabase.controller.ControllerMethodsCore;
import br.com.guilherme.javabase.exception.UnauthorizedException;
import br.com.guilherme.javabase.util.SecurityUtils;

class PermissionAccessGuardTest {

    private static final Set<String> STAFF = Set.of("CLIENT_ADMIN", "CLIENT_USER");

    private final PermissionAccessGuard guard = new PermissionAccessGuard();

    @BeforeEach
    void useCurrentUser() {
        SecurityUtils.setLoggedUserRoleSupplier(CurrentUserHolder::getRole);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        CurrentUserHolder.clear();
    }

    private static void loginAsClientUser(final String... permissions) {
        CurrentUserHolder.set(new CurrentUserHolder.Context(1L, 1L, "CLIENT_USER", "jti", Instant.now(), null, List.of()));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("user", null,
                List.of(permissions).stream().map(SimpleGrantedAuthority::new).toList()));
    }

    @Test
    void permissionResourceRequiresTheTokenPermission() {
        loginAsClientUser("READ_FLOW_SETTINGS");

        assertDoesNotThrow(() -> guard.checkAccess("FLOW_SETTINGS", ControllerMethodsCore.GET, STAFF));
        assertThrows(UnauthorizedException.class,
                () -> guard.checkAccess("FLOW_SETTINGS", ControllerMethodsCore.UPDATE, STAFF));
    }

    /** Nome em minusculas e' so' o rotulo de um controller sem permissao: vale a regra por papel. */
    @Test
    void labelThatIsNotAPermissionResourceFollowsOnlyTheRole() {
        loginAsClientUser();

        assertDoesNotThrow(() -> guard.checkAccess("service-desk", ControllerMethodsCore.GET, STAFF));
        assertThrows(UnauthorizedException.class,
                () -> guard.checkAccess("service-desk", ControllerMethodsCore.GET, Set.of("CLIENT_ADMIN")));
    }
}
