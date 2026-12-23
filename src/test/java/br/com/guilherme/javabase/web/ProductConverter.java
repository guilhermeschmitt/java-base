package br.com.guilherme.javabase.web;

import java.util.Optional;

import org.springframework.stereotype.Component;

import br.com.guilherme.javabase.converter.BaseConverterDtoImpl;
import br.com.guilherme.javabase.util.SecurityUtils;

@Component
public class ProductConverter extends
        BaseConverterDtoImpl<ProductDto, ProductDto, ProductDto, Product, ProductService, Long, ProductDto> {

    @Override
    protected Optional<ProductDto> mapToBasicDto(final Product ent, final ProductDto dto) {
        dto.setClientId(ent.getClientId());
        dto.setName(ent.getName());
        dto.setCategory(ent.getCategory());
        return Optional.of(dto);
    }

    @Override
    protected Optional<ProductDto> mapEntityToDto(final Product ent, final ProductDto dto) {
        return mapToBasicDto(ent, dto);
    }

    @Override
    protected Optional<Product> mapDtoToEntityForInsert(final ProductDto dto, final Product ent) {
        ent.setClientId(SecurityUtils.getLoggedClientId());
        return mapDtoToEntityForUpdate(dto, ent);
    }

    @Override
    protected Optional<Product> mapDtoToEntityForUpdate(final ProductDto dto, final Product ent) {
        if (dto.getClientId() != null)
            ent.setClientId(dto.getClientId());
        ent.setName(dto.getName());
        ent.setCategory(dto.getCategory());
        return Optional.of(ent);
    }
}
