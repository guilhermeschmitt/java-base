package br.com.guilherme.javabase.web;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import br.com.guilherme.javabase.test.IntegrationTest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Tokens que nao podem autenticar. */
class AuthenticationWebTest extends IntegrationTest {

    private static final String SECRET = "integration-test-secret-with-at-least-32-bytes";

    private static String signed(final String secret, final Instant expiresAt) {
        return Jwts.builder().id("jti").subject("1").claim("clientId", 42).claim("role", "CLIENT_ADMIN")
                .claim("tokenType", "access").expiration(Date.from(expiresAt))
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private void rejected(final String token) throws Exception {
        doGet(token, "/who-am-i").andExpect(status().isUnauthorized());
    }

    @Test
    void handSignedTokenWithTheRightKeyWorks() throws Exception {
        doGet(signed(SECRET, Instant.now().plusSeconds(60)), "/who-am-i").andExpect(status().isOk());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        rejected(signed(SECRET, Instant.now().minusSeconds(60)));
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        rejected(signed("another-secret-that-also-has-32-bytes!!", Instant.now().plusSeconds(60)));
    }

    @Test
    void unsignedTokenIsRejected() throws Exception {
        rejected(Jwts.builder().subject("1").claim("role", "CLIENT_ADMIN").claim("tokenType", "access").compact());
    }

    @Test
    void malformedTokenIsRejected() throws Exception {
        rejected("abc.def.ghi");
        rejected("");
    }

    @Test
    void tokenOutsideTheBearerSchemeIsIgnored() throws Exception {
        mvc.perform(MockMvcRequestBuilders.get("/who-am-i")
                .header(HttpHeaders.AUTHORIZATION, token(1L, 42L, "CLIENT_ADMIN")))
                .andExpect(status().isUnauthorized());
    }
}
