package br.com.guilherme.javabase.web;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.security.JwtAuthenticationFilter;
import br.com.guilherme.javabase.security.PublicPaths;
import br.com.guilherme.javabase.security.RestAuthenticationEntryPoint;
import br.com.guilherme.javabase.util.SecurityUtils;

/** Aplicacao minima para testar a biblioteca como um projeto consumidor a usaria. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class TestApplication {

    @Bean
    SecurityFilterChain securityFilterChain(final HttpSecurity http, final JwtAuthenticationFilter jwtFilter,
            final RestAuthenticationEntryPoint entryPoint) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .exceptionHandling(handling -> handling.authenticationEntryPoint(entryPoint))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers(HttpMethod.GET, PublicPaths.GET).permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @RestController
    static class WhoAmIController {

        @GetMapping("/who-am-i")
        Long whoAmI() {
            return SecurityUtils.getLoggedClientId();
        }
    }
}
