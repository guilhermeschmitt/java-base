package br.com.guilherme.javabase.web;

import br.com.guilherme.javabase.dto.BaseDto;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductDto extends BaseDto<Long> {

    private Long id;

    /** Deixa o teste mandar o registro para outro cliente. */
    private Long clientId;

    @NotBlank
    private String name;

    private String category;
}
