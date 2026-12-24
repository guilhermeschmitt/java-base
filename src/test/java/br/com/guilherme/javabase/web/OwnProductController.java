package br.com.guilherme.javabase.web;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;
import br.com.guilherme.javabase.util.SecurityUtils;

/** Lista so' o que o usuario logado criou, pelo {@code currentFilter}. */
@RestController
@RequestMapping("/own-products")
public class OwnProductController
        extends BaseControllerImpl<ProductDto, ProductDto, ProductDto, Product, Long, ProductDto> {

    public OwnProductController(final ProductService service, final ProductConverter converter) {
        super(service, converter, QProduct.product);
        getDispatcher().setCurrentFilter(() -> QProduct.product.createdBy.eq(SecurityUtils.getLoggedUserId()));
    }
}
