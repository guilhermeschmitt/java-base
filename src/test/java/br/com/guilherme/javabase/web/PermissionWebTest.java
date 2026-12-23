package br.com.guilherme.javabase.web;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.com.guilherme.javabase.test.IntegrationTest;

class PermissionWebTest extends IntegrationTest {

    private String tokenWith(final String role, final String letters) {
        return token(1L, 7001L, role, Map.of("permissions", Map.of("PRODUCT", letters)));
    }

    @Test
    void limitedRolesNeedThePermissionOfTheOperation() throws Exception {
        for (final String role : List.of("CLIENT_USER", "CLIENT_ADMIN")) {
            doGet(token(1L, 7001L, role), "/guarded-products").andExpect(status().isForbidden());
            doGet(tokenWith(role, "C"), "/guarded-products").andExpect(status().isForbidden());
            doGet(tokenWith(role, "R"), "/guarded-products").andExpect(status().isOk());
        }
        doDelete(tokenWith("CLIENT_ADMIN", "R"), "/guarded-products/1").andExpect(status().isForbidden());
    }

    @Test
    void thePermissionDoesNotReplaceTheRoleRule() throws Exception {
        doDelete(tokenWith("CLIENT_USER", "D"), "/guarded-products/1").andExpect(status().isForbidden());
    }

    @Test
    void otherRolesFollowOnlyTheRoleRule() throws Exception {
        doGet(token(1L, 7001L, "USER"), "/guarded-products").andExpect(status().isOk());
    }

    @Test
    void controllerWithoutResourceIgnoresPermissions() throws Exception {
        doGet(token(1L, 7001L, "CLIENT_USER"), "/products").andExpect(status().isOk());
    }

    @Test
    void customEndpointUsesThePermissionsBean() throws Exception {
        doGet(token(1L, 7001L, "CLIENT_USER"), "/guarded-products/options").andExpect(status().isForbidden());
        doGet(tokenWith("CLIENT_USER", "R"), "/guarded-products/options").andExpect(status().isForbidden());
        doGet(tokenWith("CLIENT_USER", "O"), "/guarded-products/options").andExpect(status().isOk());
        doGet(token(1L, 7001L, "USER"), "/guarded-products/options").andExpect(status().isOk());
        doGet(token(1L, null, "ADMIN"), "/guarded-products/options").andExpect(status().isForbidden());
    }
}
