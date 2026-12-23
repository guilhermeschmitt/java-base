package br.com.guilherme.javabase.security;

/**
 * Rotas sem login que todo projeto consumidor libera no proprio {@code SecurityFilterChain}, so' para GET:
 *
 * <pre>{@code
 * .requestMatchers(HttpMethod.GET, PublicPaths.GET).permitAll()
 * }</pre>
 *
 * Health ({@code show-details} desligado) e documentacao da API, que so' existe com {@code API_DOCS_ENABLED=true}
 * (ver {@code ObservabilityDefaultsPostProcessor}).
 */
public final class PublicPaths {

    public static final String[] GET = {
            "/actuator/health",
            "/actuator/health/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/swagger-ui.html"
    };

    private PublicPaths() {
    }
}
