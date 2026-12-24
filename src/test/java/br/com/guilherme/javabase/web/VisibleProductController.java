package br.com.guilherme.javabase.web;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.guilherme.javabase.controller.BaseControllerImpl;
import br.com.guilherme.javabase.util.SecurityUtils;

/** Cada usuario so' le o que criou, pelo {@code validSelectedObject}. */
@RestController
@RequestMapping("/visible-products")
public class VisibleProductController
        extends BaseControllerImpl<ProductDto, ProductDto, ProductDto, Product, Long, ProductDto> {

    public VisibleProductController(final ProductService service, final ProductConverter converter) {
        super(service, converter, QProduct.product);
        getDispatcher().setValidSelectedObject(
                product -> product.getCreatedBy().equals(SecurityUtils.getLoggedUserId()));
    }
}
