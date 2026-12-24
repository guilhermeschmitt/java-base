package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.test.IntegrationTest;

class SearchableFieldsWebTest extends IntegrationTest {

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private WidgetRepository widgets;

    private final String admin = "CLIENT_ADMIN";

    /** Uma conta e um widget dela, com nome unico. */
    private String newWidget() {
        final String name = "n" + UUID.randomUUID();
        final Account account = new Account();
        account.setClientId(42L);
        account.setName(name);
        account.setPassword("hash-" + name);
        final Widget widget = new Widget();
        widget.setClientId(42L);
        widget.setName(name);
        widget.setSecretNote("note");
        widget.setOwner(accounts.save(account));
        widgets.save(widget);
        return name;
    }

    private long total(final String url, final String search) throws Exception {
        final var result = perform(token(1L, 42L, admin),
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url).param("search", search))
                .andExpect(status().isOk());
        return body(result).get("totalElements").asLong();
    }

    private void rejected(final String url, final String param, final String value) throws Exception {
        perform(token(1L, 42L, admin),
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url).param(param, value))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = { "password==\"hash\"", "password=sw=h", "password.x=sw=h", "name==a,password>a" })
    void passwordIsNeverSearchable(final String search) throws Exception {
        rejected("/accounts", "search", search);
    }

    @ParameterizedTest
    @ValueSource(strings = { "password", "Password", "password,desc" })
    void passwordIsNeverSortable(final String sort) throws Exception {
        rejected("/accounts", "sort", sort);
    }

    @Test
    void passwordIsBlockedThroughARelationshipEvenWhenListed() throws Exception {
        rejected("/widgets", "search", "owner.password=sw=h");
        rejected("/widgets", "sort", "owner.password");
    }

    @ParameterizedTest
    @ValueSource(strings = { "secretNote==note", "owner.id==1", "name==a;secretNote==note", "name.x==a",
            "clientId==42" })
    void listedEntityRejectsOtherFieldsInTheFilter(final String search) throws Exception {
        rejected("/widgets", "search", search);
    }

    @ParameterizedTest
    @ValueSource(strings = { "secretNote", "owner.id", "Name", "name,secretNote" })
    void listedEntityRejectsOtherFieldsInTheSort(final String sort) throws Exception {
        rejected("/widgets", "sort", sort);
    }

    @Test
    void listedEntityAcceptsItsFieldsPlusIdAndActive() throws Exception {
        final String name = newWidget();

        assertEquals(1, total("/widgets", "name==" + name));
        assertEquals(1, total("/widgets", "owner.name==" + name));
        assertEquals(1, total("/widgets", "name==" + name + ";id>0;active==true"));
        for (final String sort : new String[] { "id", "active", "name,desc", "owner.name" })
            perform(token(1L, 42L, admin),
                    org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/widgets")
                            .param("sort", sort))
                    .andExpect(status().isOk());
    }

    /** O relacionamento em si nao tem operador: filtra-se por um campo dele. */
    @Test
    void relationshipComparedDirectlyIsABadRequest() throws Exception {
        rejected("/widgets", "search", "owner==1");
    }

    @Test
    void entityWithoutListAcceptsOnlyIdAndActive() throws Exception {
        newWidget();

        rejected("/accounts", "search", "name==a");
        rejected("/accounts", "search", "clientId==42");
        rejected("/accounts", "sort", "name,desc");
        total("/accounts", "id>0;active==true");
        for (final String sort : new String[] { "id", "active" })
            doGet(token(1L, 42L, admin), "/accounts?sort=" + sort).andExpect(status().isOk());
    }
}
