package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.guilherme.javabase.test.IntegrationTest;

/** Padroes que a biblioteca impoe a quem a consome, sem nenhuma propriedade declarada pelo projeto. */
class ObservabilityWebTest extends IntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = { "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness" })
    void healthIsPublic(final String url) throws Exception {
        final var result = doGet(null, url).andExpect(status().isOk());
        assertEquals("UP", body(result).get("status").asString());
    }

    @Test
    void healthHidesTheDetails() throws Exception {
        assertEquals(null, body(doGet(null, "/actuator/health")).get("components"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/actuator", "/actuator/env", "/actuator/beans", "/actuator/metrics", "/actuator/info" })
    void otherActuatorEndpointsNeedLoginAndDoNotExist(final String url) throws Exception {
        doGet(null, url).andExpect(status().isUnauthorized());
        doGet(token(1L, 42L, "CLIENT_ADMIN"), url).andExpect(status().isNotFound());
    }

    @Test
    void healthIsPublicOnlyForGet() throws Exception {
        doPost(null, "/actuator/health", null).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/v3/api-docs", "/v3/api-docs/swagger-config", "/swagger-ui.html",
            "/swagger-ui/index.html" })
    void apiDocsAreOffByDefault(final String url) throws Exception {
        doGet(null, url).andExpect(status().isNotFound());
    }
}
