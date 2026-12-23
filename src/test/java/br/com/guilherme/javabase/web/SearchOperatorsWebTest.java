package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/** Operadores do {@code ?search=} por tipo de campo e ordenacao. Tres registros num cliente so' desta classe. */
class SearchOperatorsWebTest extends IntegrationTest {

    private static final Long CLIENT = 901L;

    @Autowired
    private ProductRepository products;

    @BeforeEach
    void seed() {
        if (products.findAll().stream().anyMatch(product -> CLIENT.equals(product.getClientId())))
            return;
        save("Alpha", "tools", 1, "10.50", "2026-01-10", true, ProductStatus.ACTIVE);
        save("Beta", "tools", 5, "20.00", "2026-02-10", false, ProductStatus.DRAFT);
        save("Gamma", null, 10, "30.00", "2026-03-10", true, ProductStatus.ACTIVE);
    }

    private void save(final String name, final String category, final int quantity, final String price,
            final String releasedOn, final boolean featured, final ProductStatus status) {
        final Product product = new Product();
        product.setClientId(CLIENT);
        product.setName(name);
        product.setCategory(category);
        product.setQuantity(quantity);
        product.setPrice(new BigDecimal(price));
        product.setReleasedOn(LocalDate.parse(releasedOn));
        product.setPublishedAt(LocalDate.parse(releasedOn).atTime(12, 0));
        product.setFeatured(featured);
        product.setStatus(status);
        products.save(product);
    }

    private List<String> names(final String param, final String value) throws Exception {
        final JsonNode page = body(doGet(token(1L, CLIENT, "CLIENT_ADMIN"), "/products?" + param + "={value}", value)
                .andExpect(status().isOk()));
        final List<String> names = new ArrayList<>();
        page.get("content").forEach(item -> names.add(item.get("name").asString()));
        return names;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            name==alpha                                    | Alpha
            name!=alpha                                    | Beta,Gamma
            name=ctn=ET                                    | Beta
            name=sw=ga                                     | Gamma
            name=ew=TA                                     | Beta
            name=in=(Alpha,Gamma)                          | Alpha,Gamma
            name=nin=(Alpha,Gamma)                         | Beta
            quantity>5                                     | Gamma
            quantity>=5                                    | Beta,Gamma
            quantity<5                                     | Alpha
            quantity=bt=(2,10)                             | Beta,Gamma
            quantity=in=(1,10)                             | Alpha,Gamma
            price<=20                                      | Alpha,Beta
            releasedOn>2026-02-10                          | Gamma
            releasedOn=bt=(2026-01-01,2026-02-28)          | Alpha,Beta
            publishedAt>=2026-02-10                        | Beta,Gamma
            publishedAt<2026-02-10T11:00:00                | Alpha
            featured==false                                | Beta
            status==DRAFT                                  | Beta
            status!=DRAFT                                  | Alpha,Gamma
            category==null                                 | Gamma
            featured==true;quantity>1                      | Gamma
            name==Alpha,name==Beta                         | Alpha,Beta
            """)
    void operatorSelectsTheRecords(final String search, final String expected) throws Exception {
        // `category==null` e' texto para StringPath: nao ha' categoria "null".
        final List<String> wanted = search.equals("category==null") ? List.of() : List.of(expected.split(","));
        assertEquals(wanted, names("search", search));
    }

    @Test
    void sortFollowsTheDirection() throws Exception {
        assertEquals(List.of("Gamma", "Beta", "Alpha"), names("sort", "quantity,desc"));
        assertEquals(List.of("Alpha", "Beta", "Gamma"), names("sort", "releasedOn"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "quantity==abc", "price>x", "releasedOn>=10/01/2026", "releasedOn=in=(2026-01-10,x)",
            "publishedAt>=yesterday", "releasedOn=bt=(2026-01-01)", "publishedAt=bt=(2026-01-01)", "name==", "(name==a",
            "unknown==a" })
    void invalidSearchIsABadRequest(final String search) throws Exception {
        doGet(token(1L, CLIENT, "CLIENT_ADMIN"), "/products?search={search}", search)
                .andExpect(status().isBadRequest());
    }
}
