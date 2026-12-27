package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;
import tools.jackson.databind.JsonNode;

/**
 * Busca em colecoes aninhadas contra o banco. O mesmo rotulo e' posto em um deposito por combinacao: cada caminho
 * so' pode achar o dele. Cada deposito tem varias folhas que casam, para aparecer qualquer linha repetida.
 */
class NestedCollectionSearchWebTest extends IntegrationTest {

    @Autowired
    private DepotRepository depots;

    private String label;

    private Depot listList;
    private Depot listSet;
    private Depot setList;
    private Depot setSet;
    /** Apontam, por {@code annex}, para os depositos acima. */
    private Depot toListList;
    private Depot toSetList;
    private Depot toSetSet;

    @BeforeEach
    void createData() {
        label = "l" + UUID.randomUUID();
        listList = save(depot(true, true), null);
        listSet = save(depot(true, false), null);
        setList = save(depot(false, true), null);
        setSet = save(depot(false, false), null);
        toListList = save(new Depot(), listList);
        toSetList = save(new Depot(), setList);
        toSetSet = save(new Depot(), setSet);
    }

    /** Duas prateleiras, cada uma com duas folhas do rotulo e uma que nao casa. */
    private Depot depot(final boolean inRows, final boolean inListed) {
        final Depot depot = new Depot();
        for (int i = 0; i < 2; i++) {
            final Shelf shelf = new Shelf();
            shelf.setName("shelf-" + label + (inRows ? "-row" : "-box") + (inListed ? "-listed" : "-grouped"));
            for (final String value : new String[] { label, label, "other-" + label }) {
                final Leaf leaf = new Leaf();
                leaf.setLabel(value);
                if (inListed)
                    shelf.getListed().add(leaf);
                else
                    shelf.getGrouped().add(leaf);
            }
            assertEquals(3, inListed ? shelf.getListed().size() : shelf.getGrouped().size());
            if (inRows)
                depot.getRows().add(shelf);
            else
                depot.getBoxes().add(shelf);
        }
        assertEquals(2, inRows ? depot.getRows().size() : depot.getBoxes().size());
        return depot;
    }

    private Depot save(final Depot depot, final Depot annex) {
        depot.setClientId(42L);
        depot.setName("d-" + label);
        depot.setAnnex(annex);
        return depots.save(depot);
    }

    private JsonNode search(final String search, final int page, final int size) throws Exception {
        return body(perform(token(1L, 42L, "CLIENT_ADMIN"), get("/depots").param("search", search)
                .param("page", String.valueOf(page)).param("size", String.valueOf(size)).param("sort", "id"))
                .andExpect(status().isOk()));
    }

    private static List<Long> ids(final JsonNode page) {
        final List<Long> ids = new ArrayList<>();
        page.get("content").forEach(item -> ids.add(item.get("id").asLong()));
        return ids;
    }

    /** Os registros exatos, sem repeticao, e o total - na pagina inteira e de um em um. */
    private void assertFinds(final String search, final Depot... expected) throws Exception {
        final List<Long> wanted = java.util.Arrays.stream(expected).map(Depot::getId).sorted().toList();

        final JsonNode all = search(search, 0, 50);
        assertEquals(wanted, ids(all), search);
        assertEquals(wanted.size(), all.get("totalElements").asLong(), search);

        for (int i = 0; i < wanted.size(); i++) {
            final JsonNode one = search(search, i, 1);
            assertEquals(List.of(wanted.get(i)), ids(one), search);
            assertEquals(wanted.size(), one.get("totalElements").asLong(), search);
        }
    }

    @Test
    void listInsideList() throws Exception {
        assertFinds("rows.listed.label==" + label, listList);
    }

    @Test
    void setInsideList() throws Exception {
        assertFinds("rows.grouped.label==" + label, listSet);
    }

    @Test
    void listInsideSet() throws Exception {
        assertFinds("boxes.listed.label==" + label, setList);
    }

    @Test
    void setInsideSet() throws Exception {
        assertFinds("boxes.grouped.label==" + label, setSet);
    }

    @Test
    void setAfterARelationship() throws Exception {
        assertFinds("annex.boxes.name==shelf-" + label + "-box-grouped", toSetSet);
        assertFinds("annex.boxes.grouped.label==" + label, toSetSet);
        assertFinds("annex.boxes.listed.label==" + label, toSetList);
        assertFinds("annex.rows.listed.label==" + label, toListList);
    }

    @ParameterizedTest
    @CsvSource({ "=ctn=, {l}", "=sw=, {l}", "=ew=, {l}", "=lk=, {l}", "=in=, '({l},none)'" })
    void otherOperatorsReachTheInnerField(final String operator, final String value) throws Exception {
        // "other-<rotulo>" tambem contem e termina com o rotulo: o registro continua aparecendo uma vez so'.
        assertFinds("boxes.grouped.label" + operator + value.replace("{l}", label), setSet);
        assertFinds("rows.listed.label" + operator + value.replace("{l}", label), listList);
    }

    @Test
    void criteriaOnDifferentCollectionsCombineWithOrAndAnd() throws Exception {
        final String listed = "rows.listed.label==" + label;
        final String grouped = "boxes.grouped.label==" + label;

        assertFinds(listed + "," + grouped, listList, setSet);
        assertFinds("rows.grouped.label==" + label + ",boxes.listed.label==" + label, listSet, setList);
        assertFinds(listed + ",annex.rows.listed.label==" + label, listList, toListList);
        assertFinds(grouped + ",annex.boxes.grouped.label==" + label, setSet, toSetSet);
        assertFinds(listed + ";" + grouped);
        assertFinds(listed + ";rows.listed.label==other-" + label, listList);
        assertFinds("name==d-" + label + ";(" + listed + "," + grouped + ")", listList, setSet);
    }

    /** Em texto, {@code !=} numa colecao e' "nenhum elemento e' igual" (colecao vazia entra). */
    @Test
    void notEqualOnTextMeansNoElementIsEqual() throws Exception {
        assertFinds("name==d-" + label + ";boxes.grouped.label!=" + label, listList, listSet, setList, toListList,
                toSetList, toSetSet);
    }

    /** Ja' {@code =nin=} e' "algum elemento esta' fora da lista" (colecao vazia nao entra). */
    @Test
    void notInMeansSomeElementIsOutsideTheList() throws Exception {
        assertFinds("name==d-" + label + ";boxes.grouped.label=nin=(" + label + ")", setSet);
    }
}
