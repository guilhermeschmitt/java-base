package br.com.guilherme.javabase.web;

import org.springframework.stereotype.Component;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;
import br.com.guilherme.javabase.validator.DtoValidator;

/** Recusa o nome {@code forbidden}. */
@Component
public class ProductValidator implements DtoValidator<ProductDto, ProductDto> {

    @Override
    public void validateCreate(final ProductDto dto) {
        validate(dto);
    }

    @Override
    public void validateUpdate(final ProductDto dto) {
        validate(dto);
    }

    private void validate(final ProductDto dto) {
        if (dto.getName().startsWith("forbidden"))
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_VALUE, "name");
    }
}
