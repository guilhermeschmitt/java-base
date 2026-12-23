package br.com.guilherme.javabase.web;

import java.util.Optional;

import org.springframework.stereotype.Component;

import br.com.guilherme.javabase.converter.BaseConverterDtoImpl;

@Component
public class AccountConverter
        extends BaseConverterDtoImpl<NamedDto, NamedDto, NamedDto, Account, AccountService, Long, NamedDto> {

    @Override
    protected Optional<NamedDto> mapToBasicDto(final Account ent, final NamedDto dto) {
        dto.setName(ent.getName());
        return Optional.of(dto);
    }

    @Override
    protected Optional<NamedDto> mapEntityToDto(final Account ent, final NamedDto dto) {
        return mapToBasicDto(ent, dto);
    }

    @Override
    protected Optional<Account> mapDtoToEntityForInsert(final NamedDto dto, final Account ent) {
        return mapDtoToEntityForUpdate(dto, ent);
    }

    @Override
    protected Optional<Account> mapDtoToEntityForUpdate(final NamedDto dto, final Account ent) {
        ent.setName(dto.getName());
        return Optional.of(ent);
    }
}
