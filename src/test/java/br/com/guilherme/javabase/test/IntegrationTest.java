package br.com.guilherme.javabase.test;

import java.io.UnsupportedEncodingException;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import br.com.guilherme.javabase.security.JwtService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Base dos testes de integracao: aplicacao inteira (filtros de seguranca e de cliente inclusos) chamada por
 * MockMvc, com os containers de {@link IntegrationContainers}. O banco e' um so' para toda a execucao e os testes
 * nao o limpam: cada um cria os proprios dados, com valores unicos (e-mail, documento, nome).
 * <p>
 * Publicada no test-jar da java-base; o projeto consumidor declara as dependencias de teste (ver CLAUDE.md).
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JwtService jwtService;

    @DynamicPropertySource
    static void integrationProperties(final DynamicPropertyRegistry registry) {
        IntegrationContainers.register(registry);
        registry.add("app.jwt.secret", () -> "integration-test-secret-with-at-least-32-bytes");
        registry.add("app.jwt.access-token-ttl", () -> "15m");
        registry.add("app.jwt.refresh-token-ttl", () -> "7d");
        registry.add("app.jwt.password-reset-ttl", () -> "30m");
        registry.add("app.storage.dir", () -> "target/test-storage");
    }

    /**
     * Access token assinado sem passar por login: para os servicos que nao emitem token e para montar qualquer
     * usuario/role. Onde existe login (java-test), prefira-o.
     */
    protected String token(final Long userId, final Long clientId, final String role) {
        return token(userId, clientId, role, Map.of());
    }

    /** Idem, com as claims extras do java-test (ex.: {@code departmentId}, {@code managedDepartments}). */
    protected String token(final Long userId, final Long clientId, final String role, final Map<String, ?> claims) {
        return jwtService.generateAccessToken(userId, clientId, role, claims).token();
    }

    // Prefixo "do" para nao esconder os get()/post() estaticos do MockMvcRequestBuilders nas subclasses.
    // Token null = requisicao anonima.

    protected ResultActions doGet(final String token, final String url, final Object... vars) throws Exception {
        return perform(token, MockMvcRequestBuilders.request(HttpMethod.GET, url, vars));
    }

    protected ResultActions doPost(final String token, final String url, final Object body, final Object... vars)
            throws Exception {
        return perform(token, json(MockMvcRequestBuilders.request(HttpMethod.POST, url, vars), body));
    }

    protected ResultActions doPut(final String token, final String url, final Object body, final Object... vars)
            throws Exception {
        return perform(token, json(MockMvcRequestBuilders.request(HttpMethod.PUT, url, vars), body));
    }

    protected ResultActions doDelete(final String token, final String url, final Object... vars) throws Exception {
        return perform(token, MockMvcRequestBuilders.request(HttpMethod.DELETE, url, vars));
    }

    protected ResultActions perform(final String token, final MockHttpServletRequestBuilder request)
            throws Exception {
        if (token != null)
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(request);
    }

    /** Corpo da resposta como arvore JSON. */
    protected JsonNode body(final ResultActions result) throws UnsupportedEncodingException {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder json(final MockHttpServletRequestBuilder request, final Object body) {
        if (body != null)
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        return request;
    }
}
