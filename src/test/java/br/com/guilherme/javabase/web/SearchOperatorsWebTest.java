package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
            featured=in=(false)                            | Beta
            featured=in=(true,false)                       | Alpha,Beta,Gamma
            featured=nin=(false)                           | Alpha,Gamma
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

    @ParameterizedTest
    @ValueSource(strings = { "quantity=ctn=1", "quantity=lk=1", "price=sw=1", "quantity=ew=1", "featured>true",
            "featured=ctn=ru", "featured=bt=(false,true)", "status=ctn=DR", "status>DRAFT", "name=bt=(a,b)",
            "releasedOn=ctn=2026", "releasedOn=sw=2026", "publishedAt=ctn=2026", "name==Alpha;quantity=ctn=1",
            "name==Alpha,quantity=ctn=1" })
    void operatorTheTypeDoesNotSupportIsABadRequest(final String search) throws Exception {
        rejectedAsInvalidFilter(search);
    }

    @ParameterizedTest
    @ValueSource(strings = { "quantity=in=(1,x)", "price=bt=(1,x)", "quantity>null", "releasedOn>=null", "publishedAt<=null" })
    void valueThatDoesNotConvertIsABadRequest(final String search) throws Exception {
        rejectedAsInvalidFilter(search);
    }

    @Test
    void dateTimeComparedWithNullFiltersInsteadOfBeingIgnored() throws Exception {
        assertEquals(List.of(), names("search", "publishedAt==null"));
        assertEquals(List.of("Alpha", "Beta", "Gamma"), names("search", "publishedAt!=null"));
    }

    /** {@code active=in=(false)} cita {@code active}: sem o filtro aplicado, vinham os ativos tambem. */
    @Test
    void activeInFalseBringsOnlyTheInactive() throws Exception {
        final long client = 902L;
        final Product active = new Product();
        active.setClientId(client);
        active.setName("active" + UUID.randomUUID());
        products.save(active);
        final Product inactive = new Product();
        inactive.setClientId(client);
        inactive.setName("inactive" + UUID.randomUUID());
        inactive.setActive(false);
        products.save(inactive);

        final JsonNode page = body(doGet(token(1L, client, "CLIENT_ADMIN"), "/products?search=active=in=(false)")
                .andExpect(status().isOk()));

        assertEquals(List.of(inactive.getId()),
                page.get("content").valueStream().map(item -> item.get("id").asLong()).toList());
    }

    private void rejectedAsInvalidFilter(final String search) throws Exception {
        final JsonNode error = body(doGet(token(1L, CLIENT, "CLIENT_ADMIN"), "/products?search={search}", search)
                .andExpect(status().isBadRequest()));
        assertTrue(error.toString().contains("Invalid search filter"), error.toString());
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
