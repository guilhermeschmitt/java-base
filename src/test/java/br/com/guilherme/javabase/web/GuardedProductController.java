package br.com.guilherme.javabase.web;

import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;
import br.com.guilherme.javabase.controller.ControllerMethodsCore;

/** O mesmo CRUD de produtos, agora com recurso: cobra a permissao de API dos papeis limitados por perfil. */
@RestController
@RequestMapping("/guarded-products")
public class GuardedProductController
        extends BaseControllerImpl<ProductDto, ProductDto, ProductDto, Product, Long, ProductDto> {

    public GuardedProductController(final ProductService service, final ProductConverter converter,
            final ProductValidator validator) {
        super(service, converter, QProduct.product, validator);
        getAllowedRolesCore().put(ControllerMethodsCore.DELETE, Set.of("CLIENT_ADMIN"));
    }

    @Override
    protected String getResourceCode() {
        return "PRODUCT";
    }

    @GetMapping("/options")
    @PreAuthorize("@permissions.has('READ_PRODUCT_OPTIONS', 'USER')")
    public String options() {
        return "options";
    }
}
