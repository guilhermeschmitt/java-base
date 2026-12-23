package br.com.guilherme.javabase.security;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.env.StandardEnvironment;

class JwtServiceSecretTest {

    @ParameterizedTest
    @NullSource
    // "${JWT_SECRET}" e' o que chega quando a variavel nao existe: o binder deixa o placeholder como texto.
    @ValueSource(strings = { "", "   ", "${JWT_SECRET}" })
    void startupFailsSayingThatJwtSecretIsMissing(final String secret) {
        final JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);

        final IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> new JwtService(properties));

        assertTrue(failure.getMessage().contains("JWT_SECRET"), failure.getMessage());
    }

    @Test
    void applicationWithoutTheVariableDoesNotStart() {
        new ApplicationContextRunner()
                // Sem as variaveis do ambiente: o teste vale tambem em um terminal com JWT_SECRET exportado.
                .withInitializer(context -> context.getEnvironment().getPropertySources()
                        .remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME))
                .withPropertyValues("app.jwt.secret=${JWT_SECRET}")
                .withUserConfiguration(JwtOnly.class)
                .run(context -> {
                    assertNotNull(context.getStartupFailure());
                    assertTrue(NestedExceptionUtils.getMostSpecificCause(context.getStartupFailure()).getMessage()
                            .startsWith("JWT_SECRET ausente"));
                });
    }

    @EnableConfigurationProperties(JwtProperties.class)
    static class JwtOnly {

        @Bean
        JwtService jwtService(final JwtProperties properties) {
            return new JwtService(properties);
        }
    }
}
