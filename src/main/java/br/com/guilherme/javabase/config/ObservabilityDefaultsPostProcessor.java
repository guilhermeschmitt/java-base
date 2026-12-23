package br.com.guilherme.javabase.config;

import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Padroes de actuator e springdoc de todo projeto consumidor (o {@code application.yml} de uma biblioteca nao vale
 * para quem a consome). Entram com a menor prioridade: qualquer propriedade do projeto ou do ambiente vence.
 * <ul>
 * <li>so' o endpoint {@code health} do actuator, sem detalhes, com os grupos liveness e readiness;</li>
 * <li>documentacao da API (JSON e Swagger UI) desligada, ligada por {@code API_DOCS_ENABLED=true}.</li>
 * </ul>
 * Registrada em {@code META-INF/spring.factories}.
 */
public class ObservabilityDefaultsPostProcessor implements EnvironmentPostProcessor {

    private static final String API_DOCS = "${API_DOCS_ENABLED:false}";

    @Override
    public void postProcessEnvironment(final ConfigurableEnvironment environment, final SpringApplication application) {
        environment.getPropertySources().addLast(new MapPropertySource("javaBaseObservabilityDefaults", Map.of(
                "management.endpoints.web.exposure.include", "health",
                "management.endpoints.web.discovery.enabled", "false",
                "management.endpoint.health.show-details", "never",
                "management.endpoint.health.probes.enabled", "true",
                "springdoc.api-docs.enabled", API_DOCS,
                "springdoc.swagger-ui.enabled", API_DOCS,
                // Pageable vira page/size/sort, e nao um objeto.
                "springdoc.default-flat-param-object", "true")));
    }
}
