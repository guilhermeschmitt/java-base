package br.com.guilherme.javabase.web;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import br.com.guilherme.javabase.security.JwtAuthenticationFilter;
import br.com.guilherme.javabase.security.ProductAccess;
import br.com.guilherme.javabase.security.PublicPaths;
import br.com.guilherme.javabase.security.RestAccessDeniedHandler;
import br.com.guilherme.javabase.security.RestAuthenticationEntryPoint;
import br.com.guilherme.javabase.util.SecurityUtils;

/** Aplicacao minima para testar a biblioteca como um projeto consumidor a usaria. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class TestApplication {

    @Bean
    SecurityFilterChain securityFilterChain(final HttpSecurity http, final JwtAuthenticationFilter jwtFilter,
            final RestAuthenticationEntryPoint entryPoint, final RestAccessDeniedHandler accessDeniedHandler,
            final ObjectProvider<ProductAccess> productAccess) throws Exception {
        final ProductAccess product = productAccess.getIfAvailable();
        http.csrf(csrf -> csrf.disable())
                .exceptionHandling(handling -> handling.authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(requests -> {
                    requests.requestMatchers(HttpMethod.GET, PublicPaths.GET).permitAll();
                    if (product == null)
                        requests.anyRequest().authenticated();
                    else
                        requests.anyRequest().access(product);
                })
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @RestController
    static class WhoAmIController {

        @GetMapping("/who-am-i")
        Long whoAmI() {
            return SecurityUtils.getLoggedClientId();
        }

        @GetMapping("/events")
        SseEmitter events() {
            final SseEmitter emitter = new SseEmitter();
            emitter.complete();
            return emitter;
        }
    }
}
