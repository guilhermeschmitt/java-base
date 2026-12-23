package br.com.guilherme.javabase.web;

import org.springframework.stereotype.Service;

import br.com.guilherme.javabase.service.BaseServiceImpl;

@Service
public class ProductService extends BaseServiceImpl<Product, Long> {

    public ProductService(final ProductRepository repository) {
        super(repository);
    }
}
