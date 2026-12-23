package br.com.guilherme.javabase.web;

import br.com.guilherme.javabase.dto.BaseDto;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class NamedDto extends BaseDto<Long> {

    private Long id;

    private String name;
}
