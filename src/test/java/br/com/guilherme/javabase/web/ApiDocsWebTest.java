package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/** {@code API_DOCS_ENABLED=true}, como o projeto consumidor liga pela variavel de ambiente. */
@TestPropertySource(properties = "API_DOCS_ENABLED=true")
class ApiDocsWebTest extends IntegrationTest {

    @Test
    void docsAndSwaggerUiArePublic() throws Exception {
        doGet(null, "/v3/api-docs").andExpect(status().isOk());
        doGet(null, "/v3/api-docs/swagger-config").andExpect(status().isOk());
        doGet(null, "/swagger-ui.html").andExpect(status().is3xxRedirection());
        doGet(null, "/swagger-ui/index.html").andExpect(status().isOk());
    }

    @Test
    void genericCrudIsDocumentedWithTheConcreteTypes() throws Exception {
        final JsonNode docs = body(doGet(null, "/v3/api-docs"));
        final JsonNode paths = docs.get("paths");

        for (final String path : new String[] { "/widgets", "/widgets/{id}", "/widgets/unique", "/accounts/{id}" })
            assertNotNull(paths.get(path), path);
        assertNotNull(paths.get("/widgets/{id}").get("get"));
        assertNotNull(paths.get("/widgets/{id}").get("put"));
        assertNotNull(paths.get("/widgets/{id}").get("delete"));
        assertNotNull(docs.get("components").get("schemas").get("NamedDto").get("properties").get("name"));
        assertNull(paths.get("/actuator/health"), "actuator fora da documentacao da API");

        assertEquals(List.of("page", "size", "sort", "search", "listaID"), parameterNames(paths, "/widgets"));
        assertEquals(List.of("field", "value", "id"), parameterNames(paths, "/widgets/unique"));
    }

    private List<String> parameterNames(final JsonNode paths, final String path) {
        return paths.get(path).get("get").get("parameters").valueStream()
                .map(parameter -> parameter.get("name").asString())
                .toList();
    }
}
