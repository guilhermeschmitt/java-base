package br.com.guilherme.javabase.security;

import java.util.Collection;
import java.util.Map;
import java.util.function.Supplier;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

/**
 * Exige o produto do servico ({@code app.security.product-code}) na claim {@code products} do access token
 * ({@code [{ code, ... }]}, emitida pelo java-test com o que a pessoa acessa). So' o {@code ADMIN} global, que nao
 * tem cliente nem produtos, passa sem ela. O bean so' existe com a propriedade; o projeto consumidor o liga na
 * propria cadeia: {@code .anyRequest().access(productAccess)}. Sem usuario autenticado a resposta e' 401; sem o
 * produto, 403.
 */
public class ProductAccess implements AuthorizationManager<RequestAuthorizationContext> {

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    private final String productCode;

    public ProductAccess(final String productCode) {
        if (productCode == null || productCode.isBlank())
            throw new IllegalStateException("app.security.product-code vazio: informe o codigo do produto do servico "
                    + "ou remova a propriedade.");
        this.productCode = productCode;
    }

    @Override
    public AuthorizationResult authorize(final Supplier<? extends Authentication> authentication,
            final RequestAuthorizationContext context) {
        final Authentication user = authentication.get();
        if (user == null || !user.isAuthenticated() || user instanceof AnonymousAuthenticationToken)
            return new AuthorizationDecision(false);
        if (user.getAuthorities().stream().anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority())))
            return new AuthorizationDecision(true);
        return new AuthorizationDecision(
                includesProduct(context.getRequest().getAttribute(JwtAuthenticationFilter.PRODUCTS_ATTRIBUTE)));
    }

    /** Se a claim traz o produto; ausente ou em outro formato, nao. */
    boolean includesProduct(final Object products) {
        return products instanceof final Collection<?> list && list.stream()
                .anyMatch(item -> item instanceof final Map<?, ?> product && productCode.equals(product.get("code")));
    }
}
