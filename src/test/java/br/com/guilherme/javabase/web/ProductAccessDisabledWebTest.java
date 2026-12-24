package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.security.ProductAccess;
import br.com.guilherme.javabase.test.IntegrationTest;

/** Sem {@code app.security.product-code} nada muda: nao ha bean e o token sem produtos entra. */
class ProductAccessDisabledWebTest extends IntegrationTest {

    @Autowired
    private ObjectProvider<ProductAccess> productAccess;

    @Test
    void withoutTheProductCodeNothingIsChecked() throws Exception {
        assertNull(productAccess.getIfAvailable());
        doGet(token(1L, 42L, "CLIENT_USER"), "/who-am-i").andExpect(status().isOk());
    }
}
