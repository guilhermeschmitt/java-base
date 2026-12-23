package br.com.guilherme.javabase.web;

import java.util.Map;
import java.util.Set;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;
import br.com.guilherme.javabase.controller.ControllerMethodsCore;

/** Controller com validator, exclusao restrita ao CLIENT_ADMIN e nome unico por categoria no {@code /unique}. */
@RestController
@RequestMapping("/products")
public class ProductController
        extends BaseControllerImpl<ProductDto, ProductDto, ProductDto, Product, Long, ProductDto> {

    public ProductController(final ProductService service, final ProductConverter converter,
            final ProductValidator validator) {
        super(service, converter, QProduct.product, validator);
        getAllowedRolesCore().put(ControllerMethodsCore.DELETE, Set.of("CLIENT_ADMIN"));
        getUniqueRules().put("name", Map.of("category", "category"));
    }
}
