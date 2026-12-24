package br.com.guilherme.javabase.web;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import br.com.guilherme.javabase.test.IntegrationTest;

/** Com {@code app.security.product-code}, todo endpoint autenticado exige o produto no token. */
@TestPropertySource(properties = "app.security.product-code=TST")
class ProductAccessWebTest extends IntegrationTest {

    private static final String[] URLS = { "/who-am-i", "/events", "/products" };

    private static Map<String, Object> products(final Object claim) {
        return Map.of("products", claim);
    }

    @Test
    void theProductOpensTheService() throws Exception {
        final String token = token(1L, 42L, "CLIENT_ADMIN",
                products(List.of(Map.of("code", "OTHER"), Map.of("id", 1, "code", "TST"))));

        for (final String url : URLS)
            doGet(token, url).andExpect(status().isOk());
    }

    @Test
    void withoutTheProductEveryEndpointIsRefused() throws Exception {
        for (final String role : new String[] { "CLIENT_ADMIN", "CLIENT_USER", "USER" })
            for (final Map<String, Object> claims : List.of(Map.<String, Object>of(), products(List.of()),
                    products("TST"), products(List.of("TST")), products(List.of(Map.of("code", "OTHER"))))) {
                final String token = token(1L, 42L, role, claims);
                for (final String url : URLS)
                    doGet(token, url).andExpect(status().isForbidden());
            }
    }

    @Test
    void theGlobalAdminDoesNotDependOnProducts() throws Exception {
        doGet(token(1L, null, "ADMIN"), "/who-am-i").andExpect(status().isOk());
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        for (final String url : URLS)
            doGet(null, url).andExpect(status().isUnauthorized());
    }

    @Test
    void publicPathsStayOpen() throws Exception {
        doGet(null, "/actuator/health/liveness").andExpect(status().isOk());
        doGet(token(1L, 42L, "CLIENT_USER"), "/actuator/health/liveness").andExpect(status().isOk());
    }
}
