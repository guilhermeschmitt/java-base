package br.com.guilherme.javabase.web;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import br.com.guilherme.javabase.security.TokenBlocklistService;
import br.com.guilherme.javabase.test.IntegrationTest;

class JwtSecurityWebTest extends IntegrationTest {

    @Autowired
    private TokenBlocklistService blocklist;

    @Test
    void anonymousRequestIsRejected() throws Exception {
        doGet(null, "/who-am-i").andExpect(status().isUnauthorized());
    }

    @Test
    void tokenIdentifiesTheClient() throws Exception {
        doGet(token(1L, 42L, "CLIENT_ADMIN"), "/who-am-i")
                .andExpect(status().isOk())
                .andExpect(content().string("42"));
    }

    @Test
    void blockedTokenIsRejected() throws Exception {
        final String token = token(1L, 42L, "CLIENT_ADMIN");
        blocklist.blockAccessToken(jwtService.parseAndValidate(token).getId(), Instant.now().plusSeconds(60));

        doGet(token, "/who-am-i").andExpect(status().isUnauthorized());
    }
}
