package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/** CRUD generico pela API: status, validacao, delete logico, atualizacao concorrente, papeis e {@code /unique}. */
class GenericCrudWebTest extends IntegrationTest {

    private static final Long CLIENT = 701L;

    @Autowired
    private ProductRepository products;

    private String admin() {
        return token(1L, CLIENT, "CLIENT_ADMIN");
    }

    private static String unique() {
        return "p" + UUID.randomUUID();
    }

    private static ProductDto product(final String name, final String category) {
        final ProductDto dto = new ProductDto();
        dto.setName(name);
        dto.setCategory(category);
        return dto;
    }

    private JsonNode create(final String name) throws Exception {
        return body(doPost(admin(), "/products?response=true", product(name, "c")).andExpect(status().isCreated()));
    }

    private static ProductDto update(final JsonNode created, final String name) {
        final ProductDto dto = product(name, "c");
        dto.setId(created.get("id").asLong());
        return dto;
    }

    private long count(final String search) throws Exception {
        return body(doGet(admin(), "/products?search={search}", search).andExpect(status().isOk()))
                .get("totalElements").asLong();
    }

    @Test
    void createAnswersNothingTheIdOrTheRecord() throws Exception {
        assertEquals("", doPost(admin(), "/products", product(unique(), "c")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        final JsonNode id = body(doPost(admin(), "/products?responseID=true", product(unique(), "c")));
        assertTrue(id.get("id").asLong() > 0);
        assertTrue(id.get("name").isNull());

        final String name = unique();
        final JsonNode created = create(name);
        assertEquals(name, created.get("name").asString());
        assertEquals(CLIENT, created.get("clientId").asLong());
    }

    @Test
    void beanValidationAndTheValidatorRejectTheCreate() throws Exception {
        doPost(admin(), "/products", product(" ", "c")).andExpect(status().isBadRequest());

        final String name = "forbidden" + unique();
        doPost(admin(), "/products", product(name, "c")).andExpect(status().isBadRequest());
        assertEquals(0, count("name==" + name));
    }

    @Test
    void validatorAlsoRunsOnUpdate() throws Exception {
        final String name = unique();
        final JsonNode created = create(name);

        doPut(admin(), "/products/{id}", update(created, "forbidden"), created.get("id").asLong())
                .andExpect(status().isBadRequest());

        assertEquals(1, count("name==" + name));
    }

    @Test
    void updateChangesTheRecordAndRefreshesTheCachedGet() throws Exception {
        final JsonNode created = create(unique());
        final long id = created.get("id").asLong();
        doGet(admin(), "/products/{id}", id).andExpect(status().isOk());

        final String renamed = unique();
        doPut(admin(), "/products/{id}", update(created, renamed), id).andExpect(status().isOk());

        assertEquals(renamed, body(doGet(admin(), "/products/{id}", id)).get("name").asString());
    }

    @Test
    void updateWithAnotherIdOrAnOldVersionIsAConflict() throws Exception {
        final JsonNode created = create(unique());
        final long id = created.get("id").asLong();

        doPut(admin(), "/products/{id}", update(created, unique()), id + 1).andExpect(status().isConflict());

        final ProductDto stale = update(created, unique());
        stale.setUpdatedAt(products.findById(id).orElseThrow().getUpdatedAt().minusSeconds(1));
        doPut(admin(), "/products/{id}", stale, id).andExpect(status().isConflict());
    }

    @Test
    void deleteIsLogicalAndLeavesTheRecordReachableById() throws Exception {
        final String name = unique();
        final long id = create(name).get("id").asLong();

        doDelete(admin(), "/products/{id}", id).andExpect(status().isOk());

        assertEquals(0, count("name==" + name));
        assertEquals(1, count("name==" + name + ";active==false"));
        assertFalse(body(doGet(admin(), "/products/{id}", id)).get("active").asBoolean());
    }

    @Test
    void missingRecordIsNotFound() throws Exception {
        doGet(admin(), "/products/{id}", 999_999_999L).andExpect(status().isNotFound());
        doDelete(admin(), "/products/{id}", 999_999_999L).andExpect(status().isNotFound());
    }

    @Test
    void operationRestrictedToARoleRejectsTheOthers() throws Exception {
        final long id = create(unique()).get("id").asLong();

        doDelete(token(2L, CLIENT, "CLIENT_USER"), "/products/{id}", id).andExpect(status().isForbidden());

        assertTrue(body(doGet(admin(), "/products/{id}", id)).get("active").asBoolean());
    }

    @Test
    void blockedMethodAndUndeclaredUniqueAreNotImplemented() throws Exception {
        doDelete(admin(), "/accounts/{id}", 1L).andExpect(status().isNotImplemented());
        doGet(admin(), "/accounts/unique?field=name&value=a").andExpect(status().isNotImplemented());
    }

    @Test
    void uniqueLooksAtTheScopeAndIgnoresTheRecordItself() throws Exception {
        final String name = unique();
        final long id = create(name).get("id").asLong();
        final String url = "/products/unique?field=name&value={value}&category={category}";

        assertFalse(isUnique(url, name, "c"));
        assertTrue(isUnique(url, name, "other"));
        assertTrue(isUnique(url, unique(), "c"));
        assertTrue(isUnique(url + "&id=" + id, name, "c"));

        doDelete(admin(), "/products/{id}", id);
        assertFalse(isUnique(url, name, "c"), "inativo continua ocupando o nome");
    }

    @Test
    void uniqueRejectsUnlistedFieldAndMissingScope() throws Exception {
        doGet(admin(), "/products/unique?field=category&value=a").andExpect(status().isBadRequest());
        doGet(admin(), "/products/unique?field=name&value=a").andExpect(status().isBadRequest());
    }

    private boolean isUnique(final String url, final String name, final String category) throws Exception {
        return body(doGet(admin(), url, name, category).andExpect(status().isOk())).get("unique").asBoolean();
    }

    @Test
    void duplicatedUniqueColumnIsABadRequestOnCreateAndOnUpdate() throws Exception {
        final String name = unique();
        create(name);
        final JsonNode onCreate = body(doPost(admin(), "/products", product(name, "c"))
                .andExpect(status().isBadRequest()));

        final JsonNode other = create(unique());
        final JsonNode onUpdate = body(doPut(admin(), "/products/{id}", update(other, name), other.get("id").asLong())
                .andExpect(status().isBadRequest()));

        // Nem a restricao nem o valor do banco vao para quem chamou.
        // Sem Accept-Language a resposta sai em ingles, seja qual for o locale da JVM.
        final String generic = "Operation not allowed for this record";
        assertEquals(generic, onCreate.get("message").asString());
        assertEquals(generic, onUpdate.get("message").asString());
    }

    @Test
    void getByIdReflectsAWriteMadeOutsideTheCrud() throws Exception {
        final Long id = create(unique()).get("id").asLong();
        doGet(admin(), "/products/{id}", id).andExpect(status().isOk());

        final Product product = products.findById(id).orElseThrow();
        final String renamed = unique();
        product.setName(renamed);
        products.save(product);

        assertEquals(renamed, body(doGet(admin(), "/products/{id}", id)).get("name").asString());
    }
}
