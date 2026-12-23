package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

import br.com.guilherme.javabase.test.IntegrationTest;
import io.jsonwebtoken.JwtException;

class JwtTokenTypeWebTest extends IntegrationTest {

    @Test
    void refreshTokenDoesNotAuthenticate() throws Exception {
        doGet(jwtService.generateRefreshToken(1L).token(), "/who-am-i").andExpect(status().isUnauthorized());
    }

    @Test
    void accessTokenWithoutRoleDoesNotAuthenticate() throws Exception {
        doGet(token(1L, 42L, null), "/who-am-i").andExpect(status().isUnauthorized());
    }

    @Test
    void extraClaimsCannotTurnARefreshTokenTypeIntoAccess() {
        assertThrows(JwtException.class,
                () -> jwtService.parseRefreshToken(token(1L, 42L, "CLIENT_ADMIN")));
    }
}
