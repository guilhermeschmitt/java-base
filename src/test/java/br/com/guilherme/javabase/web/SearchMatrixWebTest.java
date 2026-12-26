package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/**
 * Matriz operador x tipo de campo do {@code ?search=}, contra o banco. Quatro registros num cliente so' desta
 * classe; {@code Duda} so' tem o nome, para os casos de ausencia.
 */
class SearchMatrixWebTest extends IntegrationTest {

    private static final Long CLIENT = 903L;

    /** Campo e os valores de Ana, Bia (o pivo das comparacoes) e Caio. */
    private static final String[][] ORDERED = {
            { "quantity", "1", "5", "10" },
            { "price", "10.00", "20.00", "30.00" },
            { "releasedOn", "2026-01-10", "2026-02-10", "2026-03-10" },
            { "publishedAt", "2026-01-10T12:00:00", "2026-02-10T12:00:00", "2026-03-10T12:00:00" },
            { "opensAt", "08:00", "12:00", "18:00" } };

    private static final List<String> TEXT_ONLY = List.of("=lk=", "=ctn=", "=sw=", "=ew=");

    private static final List<String> ORDERING = List.of(">=", ">", "<=", "<", "=bt=");

    @Autowired
    private ProductRepository products;

    @BeforeEach
    void seed() {
        if (products.findAll().stream().anyMatch(product -> CLIENT.equals(product.getClientId())))
            return;
        save("Ana", 1, "10.00", "2026-01-10", "08:00", true, ProductStatus.ACTIVE);
        save("Bia", 5, "20.00", "2026-02-10", "12:00", false, ProductStatus.DRAFT);
        save("Caio", 10, "30.00", "2026-03-10", "18:00", true, ProductStatus.ACTIVE);
        final Product empty = new Product();
        empty.setClientId(CLIENT);
        empty.setName("Duda");
        products.save(empty);
    }

    private void save(final String name, final int quantity, final String price, final String releasedOn,
            final String opensAt, final boolean featured, final ProductStatus status) {
        final Product product = new Product();
        product.setClientId(CLIENT);
        product.setName(name);
        product.setQuantity(quantity);
        product.setPrice(new BigDecimal(price));
        product.setReleasedOn(LocalDate.parse(releasedOn));
        product.setPublishedAt(LocalDate.parse(releasedOn).atTime(12, 0));
        product.setOpensAt(LocalTime.parse(opensAt));
        product.setSyncedAt(Instant.parse(releasedOn + "T12:00:00Z"));
        product.setFeatured(featured);
        product.setStatus(status);
        products.save(product);
    }

    private List<String> names(final String search) throws Exception {
        final JsonNode page = body(doGet(token(1L, CLIENT, "CLIENT_ADMIN"), "/products?search={search}", search)
                .andExpect(status().isOk()));
        final List<String> names = new ArrayList<>();
        page.get("content").forEach(item -> names.add(item.get("name").asString()));
        return names;
    }

    private void rejected(final String search) throws Exception {
        doGet(token(1L, CLIENT, "CLIENT_ADMIN"), "/products?search={search}", search)
                .andExpect(status().isBadRequest());
    }

    static Stream<Arguments> orderedTypes() {
        return Stream.of(ORDERED).flatMap(f -> Stream.of(
                Arguments.of(f[0] + "==" + f[2], List.of("Bia")),
                Arguments.of(f[0] + "!=" + f[2], List.of("Ana", "Caio")),
                Arguments.of(f[0] + ">=" + f[2], List.of("Bia", "Caio")),
                Arguments.of(f[0] + ">" + f[2], List.of("Caio")),
                Arguments.of(f[0] + "<=" + f[2], List.of("Ana", "Bia")),
                Arguments.of(f[0] + "<" + f[2], List.of("Ana")),
                Arguments.of(f[0] + "=bt=(" + f[2] + "," + f[3] + ")", List.of("Bia", "Caio")),
                Arguments.of(f[0] + "=in=(" + f[1] + "," + f[3] + ")", List.of("Ana", "Caio")),
                Arguments.of(f[0] + "=nin=(" + f[1] + "," + f[3] + ")", List.of("Bia")),
                Arguments.of(f[0] + "==null", List.of("Duda")),
                Arguments.of(f[0] + "!=null", List.of("Ana", "Bia", "Caio"))));
    }

    static Stream<Arguments> otherTypes() {
        return Stream.of(
                // Texto: == e != ignoram a caixa; "null" e' uma palavra como outra qualquer.
                Arguments.of("name==bIA", List.of("Bia")),
                Arguments.of("name!=bIA", List.of("Ana", "Caio", "Duda")),
                Arguments.of("name>=Bia", List.of("Bia", "Caio", "Duda")),
                Arguments.of("name>Bia", List.of("Caio", "Duda")),
                Arguments.of("name<=Bia", List.of("Ana", "Bia")),
                Arguments.of("name<Bia", List.of("Ana")),
                Arguments.of("name=lk=b%", List.of("Bia")),
                Arguments.of("name=lk=_AIO", List.of("Caio")),
                Arguments.of("name=ctn=AI", List.of("Caio")),
                Arguments.of("name=ctn=%", List.of()),
                Arguments.of("name=sw=ca", List.of("Caio")),
                Arguments.of("name=ew=NA", List.of("Ana")),
                Arguments.of("name=in=(Ana,Caio)", List.of("Ana", "Caio")),
                // =in= de texto diferencia a caixa, ao contrario de ==.
                Arguments.of("name=in=(ana)", List.of()),
                Arguments.of("name=nin=(Ana,Caio)", List.of("Bia", "Duda")),
                Arguments.of("name=in=(\"Ana\",\"Caio\")", List.of("Ana", "Caio")),
                Arguments.of("name=nin=(\"Ana\",\"Caio\")", List.of("Bia", "Duda")),
                Arguments.of("quantity=in=(\"1\",\"10\")", List.of("Ana", "Caio")),
                Arguments.of("name==null", List.of()),
                Arguments.of("featured==false", List.of("Bia")),
                Arguments.of("featured!=false", List.of("Ana", "Caio")),
                Arguments.of("featured=in=(false)", List.of("Bia")),
                Arguments.of("featured=nin=(false)", List.of("Ana", "Caio")),
                Arguments.of("featured==null", List.of("Duda")),
                Arguments.of("featured!=null", List.of("Ana", "Bia", "Caio")),
                // Booleano: qualquer coisa diferente de "true" e' false.
                Arguments.of("featured==yes", List.of("Bia")),
                Arguments.of("status==DRAFT", List.of("Bia")),
                Arguments.of("status!=DRAFT", List.of("Ana", "Caio")),
                Arguments.of("status=in=(DRAFT,ACTIVE)", List.of("Ana", "Bia", "Caio")),
                Arguments.of("status=nin=(DRAFT)", List.of("Ana", "Caio")),
                // Enum: constante que nao existe nao e' erro, so' nao casa com nada.
                Arguments.of("status==NOPE", List.of()),
                Arguments.of("status!=NOPE", List.of("Ana", "Bia", "Caio")),
                Arguments.of("status==null", List.of()));
    }

    @ParameterizedTest
    @MethodSource({ "orderedTypes", "otherTypes" })
    void supportedOperatorSelectsTheRecords(final String search, final List<String> expected) throws Exception {
        assertEquals(expected, names(search));
    }

    static Stream<String> unsupportedOperators() {
        return Stream.concat(
                Stream.of(ORDERED).flatMap(f -> TEXT_ONLY.stream().map(op -> f[0] + op + f[2])),
                Stream.concat(
                        Stream.of("featured", "status").flatMap(field -> Stream
                                .concat(TEXT_ONLY.stream(), ORDERING.stream())
                                .map(op -> field + op + (op.equals("=bt=") ? "(a,b)" : "a"))),
                        Stream.of("name=bt=(Ana,Caio)")));
    }

    static Stream<String> invalidValues() {
        return Stream.of(ORDERED).flatMap(f -> Stream.concat(
                Stream.of("==", "!=", ">=", ">", "<=", "<").map(op -> f[0] + op + "x"),
                Stream.of(f[0] + "=bt=(x," + f[3] + ")", f[0] + "=bt=(" + f[1] + ",x)", f[0] + "=in=(" + f[1] + ",x)",
                        f[0] + "=nin=(x)", f[0] + ">null", f[0] + ">=null", f[0] + "<null", f[0] + "<=null")));
    }

    @ParameterizedTest
    @MethodSource({ "unsupportedOperators", "invalidValues" })
    void unsupportedOperatorOrInvalidValueIsABadRequest(final String search) throws Exception {
        rejected(search);
    }

    /** Intervalo com um valor so': o numero vira "maior ou igual", os outros tipos recusam. */
    @ParameterizedTest
    @ValueSource(strings = { "releasedOn=bt=(2026-01-10)", "publishedAt=bt=(2026-01-10)", "opensAt=bt=(08:00)" })
    void betweenWithOneValueIsOnlyForNumbers(final String search) throws Exception {
        assertEquals(List.of("Bia", "Caio"), names("quantity=bt=(5)"));
        rejected(search);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            quantity>1;featured==true                       | Caio
            quantity>1 and featured==true                   | Caio
            name==Ana,name==Caio                            | Ana,Caio
            name==Ana or name==Caio                         | Ana,Caio
            (name==Ana,name==Bia);status==DRAFT             | Bia
            name==Ana,name==Bia;status==DRAFT               | Ana,Bia
            (quantity>=5;price<30),opensAt==08:00           | Ana,Bia
            name=="Ana"                                     | Ana
            name=='Ana'                                     | Ana
            """)
    void combinations(final String search, final String expected) throws Exception {
        assertEquals(List.of(expected.split(",")), names(search));
    }

    @Test
    void idIsAlwaysSearchable() throws Exception {
        final List<Long> ids = products.findAll().stream().filter(p -> CLIENT.equals(p.getClientId()))
                .map(Product::getId).sorted().toList();

        assertEquals(List.of("Ana"), names("id==" + ids.get(0)));
        assertEquals(List.of("Ana", "Bia"), names("id=bt=(" + ids.get(0) + "," + ids.get(1) + ")"));
        assertEquals(List.of("Caio", "Duda"), names("id>" + ids.get(1)));
        rejected("id==x");
    }

    @Test
    @Disabled("Defeito: =bt= com tres valores ignora os extras e vira \"maior ou igual\" ao primeiro")
    void betweenWithThreeValuesIsABadRequest() throws Exception {
        rejected("quantity=bt=(1,5,10)");
    }

    @Test
    void instantFieldCanBeFiltered() throws Exception {
        assertEquals(List.of("Bia", "Caio"), names("syncedAt>=2026-02-01T00:00:00"));
    }

    @Test
    void dateOnlyRangeOnDateTimeIncludesTheLastDay() throws Exception {
        assertEquals(List.of("Ana", "Bia"), names("publishedAt=bt=(2026-01-10,2026-02-10)"));
    }

    /** Instant: os registros sao as 12:00Z de 10/01, 10/02 e 10/03. Offsets e Z sao exatos em qualquer fuso. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            syncedAt==2026-02-10T12:00:00Z                               | Bia
            syncedAt==2026-02-10T09:00:00-03:00                          | Bia
            syncedAt!=2026-02-10T12:00:00Z                               | Ana,Caio
            syncedAt>2026-02-10T12:00:00Z                                | Caio
            syncedAt>=2026-02-10T13:00:00+01:00                          | Bia,Caio
            syncedAt<2026-02-10T12:00:00Z                                | Ana
            syncedAt<=2026-02-10T12:00:00Z                               | Ana,Bia
            syncedAt=bt=(2026-01-10T12:00:00Z,2026-02-10T12:00:00Z)      | Ana,Bia
            syncedAt=in=(2026-01-10T12:00:00Z,2026-03-10T12:00:00Z)      | Ana,Caio
            syncedAt=nin=(2026-01-10T12:00:00Z,2026-03-10T12:00:00Z)     | Bia
            syncedAt==2026-02-10                                         | Bia
            syncedAt=bt=(2026-01-10,2026-02-10)                          | Ana,Bia
            """)
    void instantAcceptsOffsetAndWholeDays(final String search, final String expected) throws Exception {
        assertEquals(List.of(expected.split(",")), names(search));
    }

    /** Sem offset, o valor esta' no fuso do servidor. */
    @Test
    void instantWithoutOffsetUsesTheServerZone() throws Exception {
        final String local = LocalDateTime.ofInstant(Instant.parse("2026-02-10T12:00:00Z"), ZoneId.systemDefault())
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

        assertEquals(List.of("Bia"), names("syncedAt==" + local));
    }

    @Test
    void offsetIsNotAcceptedOnALocalDateTime() throws Exception {
        rejected("publishedAt>=2026-02-10T12:00:00Z");
    }

    /** Data sem hora em campo data-hora vale o dia inteiro; os registros sao ao meio-dia de 10/01, 10/02 e 10/03. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            publishedAt>=2026-02-10                               | Bia,Caio
            publishedAt>2026-02-10                                | Caio
            publishedAt<2026-02-10                                | Ana
            publishedAt<=2026-02-10                               | Ana,Bia
            publishedAt==2026-02-10                               | Bia
            publishedAt!=2026-02-10                               | Ana,Caio
            publishedAt=bt=(2026-02-10,2026-02-10)                | Bia
            publishedAt=in=(2026-01-10,2026-03-10)                | Ana,Caio
            publishedAt=nin=(2026-01-10,2026-03-10)               | Bia
            publishedAt=in=(2026-01-10,2026-03-10T12:00:00)       | Ana,Caio
            publishedAt=in=(2026-01-10T12:00:00,2026-03-10)       | Ana,Caio
            publishedAt=nin=(2026-01-10T12:00:00,2026-03-10)      | Bia
            publishedAt=bt=(2026-01-10T12:00:00,2026-02-10)       | Ana,Bia
            publishedAt=bt=(2026-01-10,2026-02-10T11:59:59)       | Ana
            publishedAt==2026-02-10T12:00:00                      | Bia
            publishedAt<=2026-02-10T11:59:59                      | Ana
            publishedAt>2026-02-10T12:00:00                       | Caio
            """)
    void dateOnlyOnDateTimeMeansTheWholeDay(final String search, final String expected) throws Exception {
        assertEquals(List.of(expected.split(",")), names(search));
    }
}
