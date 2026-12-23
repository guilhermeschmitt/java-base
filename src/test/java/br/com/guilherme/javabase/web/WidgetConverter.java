package br.com.guilherme.javabase.web;

import java.util.Optional;

import org.springframework.stereotype.Component;

import br.com.guilherme.javabase.converter.BaseConverterDtoImpl;

@Component
public class WidgetConverter
        extends BaseConverterDtoImpl<NamedDto, NamedDto, NamedDto, Widget, WidgetService, Long, NamedDto> {

    @Override
    protected Optional<NamedDto> mapToBasicDto(final Widget ent, final NamedDto dto) {
        dto.setName(ent.getName());
        return Optional.of(dto);
    }

    @Override
    protected Optional<NamedDto> mapEntityToDto(final Widget ent, final NamedDto dto) {
        return mapToBasicDto(ent, dto);
    }

    @Override
    protected Optional<Widget> mapDtoToEntityForInsert(final NamedDto dto, final Widget ent) {
        return mapDtoToEntityForUpdate(dto, ent);
    }

    @Override
    protected Optional<Widget> mapDtoToEntityForUpdate(final NamedDto dto, final Widget ent) {
        ent.setName(dto.getName());
        return Optional.of(ent);
    }
}
