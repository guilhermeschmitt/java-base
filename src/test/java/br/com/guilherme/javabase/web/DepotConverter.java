package br.com.guilherme.javabase.web;

import java.util.Optional;

import org.springframework.stereotype.Component;

import br.com.guilherme.javabase.converter.BaseConverterDtoImpl;

@Component
public class DepotConverter
        extends BaseConverterDtoImpl<NamedDto, NamedDto, NamedDto, Depot, DepotService, Long, NamedDto> {

    @Override
    protected Optional<NamedDto> mapToBasicDto(final Depot ent, final NamedDto dto) {
        dto.setName(ent.getName());
        return Optional.of(dto);
    }

    @Override
    protected Optional<NamedDto> mapEntityToDto(final Depot ent, final NamedDto dto) {
        return mapToBasicDto(ent, dto);
    }

    @Override
    protected Optional<Depot> mapDtoToEntityForInsert(final NamedDto dto, final Depot ent) {
        return mapDtoToEntityForUpdate(dto, ent);
    }

    @Override
    protected Optional<Depot> mapDtoToEntityForUpdate(final NamedDto dto, final Depot ent) {
        ent.setName(dto.getName());
        return Optional.of(ent);
    }
}
