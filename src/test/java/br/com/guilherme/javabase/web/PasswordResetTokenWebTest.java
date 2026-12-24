package br.com.guilherme.javabase.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import br.com.guilherme.javabase.security.PasswordResetTokenService;
import br.com.guilherme.javabase.test.IntegrationTest;

class PasswordResetTokenWebTest extends IntegrationTest {

    @Autowired
    private PasswordResetTokenService tokens;

    @Autowired
    private StringRedisTemplate redis;

    private Duration ttlOf(final String token) {
        return Duration.ofSeconds(redis.getExpire("auth:password-reset:" + token));
    }

    private void assertExpiresIn(final Duration expected, final String token) {
        final Duration ttl = ttlOf(token);
        assertTrue(ttl.compareTo(expected) <= 0 && ttl.compareTo(expected.minusMinutes(1)) > 0, ttl.toString());
    }

    @Test
    void defaultTtlComesFromTheConfiguration() {
        assertExpiresIn(Duration.ofMinutes(30), tokens.generate(7L));
    }

    @Test
    void ttlCanBeChosenByTheCaller() {
        final String token = tokens.generate(7L, Duration.ofHours(72));

        assertExpiresIn(Duration.ofHours(72), token);
        assertEquals(Optional.of(7L), tokens.resolve(token));
    }

    @Test
    void consumedTokenNoLongerResolves() {
        final String token = tokens.generate(7L);
        tokens.consume(token);

        assertEquals(Optional.empty(), tokens.resolve(token));
    }

    @Test
    void consumeGivesTheUserOnlyOnce() {
        final String token = tokens.generate(10L);

        assertEquals(Optional.of(10L), tokens.consume(token));
        assertEquals(Optional.empty(), tokens.consume(token));
    }

    @Test
    void newTokenInvalidatesTheEarlierOnesOfTheSameUser() {
        final String welcome = tokens.generate(8L, Duration.ofHours(72));
        final String otherUser = tokens.generate(9L);

        final String recovery = tokens.generate(8L);

        assertEquals(Optional.empty(), tokens.resolve(welcome));
        assertEquals(Optional.of(8L), tokens.resolve(recovery));
        assertEquals(Optional.of(9L), tokens.resolve(otherUser));

        final String again = tokens.generate(8L, Duration.ofHours(72));

        assertEquals(Optional.empty(), tokens.resolve(recovery));
        assertEquals(Optional.of(8L), tokens.resolve(again));
    }

    @Test
    void unknownTokenDoesNotResolve() {
        assertEquals(Optional.empty(), tokens.resolve("nope"));
    }
}
