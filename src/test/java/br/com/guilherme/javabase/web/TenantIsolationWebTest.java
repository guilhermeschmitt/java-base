package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/** Um cliente nao le, altera, exclui nem cria dados de outro pelo CRUD generico. */
class TenantIsolationWebTest extends IntegrationTest {

    private static final Long OWNER = 801L;
    private static final Long INTRUDER = 802L;

    @Autowired
    private ProductRepository products;

    private String owner() {
        return token(1L, OWNER, "CLIENT_ADMIN");
    }

    private String intruder() {
        return token(2L, INTRUDER, "CLIENT_ADMIN");
    }

    private Product ownersProduct() {
        final Product product = new Product();
        product.setClientId(OWNER);
        product.setName("t" + UUID.randomUUID());
        return products.save(product);
    }

    private static ProductDto dto(final Long id, final Long clientId, final String name) {
        final ProductDto dto = new ProductDto();
        dto.setId(id);
        dto.setClientId(clientId);
        dto.setName(name);
        return dto;
    }

    @Test
    void getByIdIsNotFoundEvenAfterTheOwnerCachedIt() throws Exception {
        final long id = ownersProduct().getId();
        doGet(owner(), "/products/{id}", id).andExpect(status().isOk());

        doGet(intruder(), "/products/{id}", id).andExpect(status().isNotFound());
    }

    @Test
    void listsDoNotReturnIt() throws Exception {
        final Product product = ownersProduct();

        for (final String url : new String[] { "/products?search=name=={value}", "/products?listaID={value}" }) {
            final Object value = url.contains("listaID") ? product.getId() : product.getName();
            assertEquals(1, total(owner(), url, value), url);
            assertEquals(0, total(intruder(), url, value), url);
        }
    }

    @Test
    void updateAndDeleteAreNotFound() throws Exception {
        final Product product = ownersProduct();

        doPut(intruder(), "/products/{id}", dto(product.getId(), null, "stolen" + product.getId()), product.getId())
                .andExpect(status().isNotFound());
        doDelete(intruder(), "/products/{id}", product.getId()).andExpect(status().isNotFound());

        final Product stored = products.findById(product.getId()).orElseThrow();
        assertEquals(product.getName(), stored.getName());
        assertEquals(true, stored.getActive());
    }

    @Test
    void recordCannotBeMovedToAnotherClient() throws Exception {
        final Product product = ownersProduct();

        doPut(owner(), "/products/{id}", dto(product.getId(), INTRUDER, product.getName()), product.getId())
                .andExpect(status().isForbidden());

        assertEquals(OWNER, products.findById(product.getId()).orElseThrow().getClientId());
    }

    @Test
    void uniqueDoesNotSeeTheOtherClient() throws Exception {
        final Product product = ownersProduct();
        product.setCategory("c");
        products.save(product);

        final JsonNode result = body(doGet(intruder(), "/products/unique?field=name&value={value}&category=c",
                product.getName()));

        assertEquals(true, result.get("unique").asBoolean());
    }

    private long total(final String token, final String url, final Object value) throws Exception {
        return body(doGet(token, url, value).andExpect(status().isOk())).get("totalElements").asLong();
    }
}
