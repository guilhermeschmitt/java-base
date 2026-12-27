package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/** Controller que restringe a leitura por usuario: vale por id (com o cache quente) e por {@code ?listaID=}. */
class ReadScopeWebTest extends IntegrationTest {

    private final long client = ThreadLocalRandom.current().nextLong(1_000_000L, 1_000_000_000L);

    private String userA() {
        return token(1L, client, "CLIENT_ADMIN");
    }

    private String userB() {
        return token(2L, client, "CLIENT_ADMIN");
    }

    private long createdBy(final String token) throws Exception {
        final ProductDto dto = new ProductDto();
        dto.setName("s" + UUID.randomUUID());
        return body(doPost(token, "/products?responseID=true", dto).andExpect(status().isCreated())).get("id")
                .asLong();
    }

    @Test
    void getByIdIsEmptyForAnotherUserEvenAfterTheOwnerReadIt() throws Exception {
        final long id = createdBy(userA());
        doGet(userA(), "/visible-products/{id}", id).andExpect(status().isOk());

        doGet(userB(), "/visible-products/{id}", id).andExpect(status().isNoContent());
        doGet(userA(), "/visible-products/{id}", id).andExpect(status().isOk());
    }

    @Test
    void listByIdAppliesTheCurrentFilter() throws Exception {
        assertListByIdOnlyReturnsTheOwn("/own-products");
    }

    @Test
    void listByIdAppliesTheValidSelectedObject() throws Exception {
        assertListByIdOnlyReturnsTheOwn("/visible-products");
    }

    @Test
    void writesApplyTheCurrentFilter() throws Exception {
        assertOnlyTheOwnerWrites("/own-products");
    }

    @Test
    void writesApplyTheValidSelectedObject() throws Exception {
        assertOnlyTheOwnerWrites("/visible-products");
    }

    private void assertOnlyTheOwnerWrites(final String url) throws Exception {
        final long id = createdBy(userA());
        final ProductDto changed = new ProductDto();
        changed.setId(id);
        changed.setName("s" + UUID.randomUUID());

        doPut(userB(), url + "/{id}", changed, id).andExpect(status().isNoContent());
        doDelete(userB(), url + "/{id}", id).andExpect(status().isNoContent());

        final JsonNode untouched = body(doGet(userA(), "/products/{id}", id).andExpect(status().isOk()));
        assertNotEquals(changed.getName(), untouched.get("name").asString());
        assertTrue(untouched.get("active").asBoolean());

        doPut(userA(), url + "/{id}", changed, id).andExpect(status().isOk());
        doDelete(userA(), url + "/{id}", id).andExpect(status().isOk());
        assertFalse(body(doGet(userA(), "/products/{id}", id)).get("active").asBoolean());
    }

    private void assertListByIdOnlyReturnsTheOwn(final String url) throws Exception {
        final long ofA = createdBy(userA());
        final long ofB = createdBy(userB());

        final JsonNode result = body(doGet(userB(), url + "?listaID={a},{b}", ofA, ofB).andExpect(status().isOk()));

        assertEquals(List.of(ofB),
                result.get("content").valueStream().map(item -> item.get("id").asLong()).toList());
    }
}
