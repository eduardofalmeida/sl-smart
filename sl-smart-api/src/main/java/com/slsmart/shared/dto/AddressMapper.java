package com.slsmart.shared.dto;

import com.slsmart.shared.domain.Address;
import com.slsmart.shared.mapper.SlSmartMapperConfig;
import java.util.stream.Stream;
import org.mapstruct.Mapper;

@Mapper(config = SlSmartMapperConfig.class)
public interface AddressMapper {

    AddressDto toDto(Address address);

    /** Normaliza espaços e CEP; endereço totalmente vazio vira nulo. */
    default Address toEntity(AddressDto dto) {
        if (dto == null || Stream.of(dto.street(), dto.number(), dto.complement(), dto.district(), dto.city(),
                dto.state(), dto.zipCode()).allMatch(AddressMapper::isBlank)) {
            return null;
        }
        String zip = isBlank(dto.zipCode()) ? null : dto.zipCode().replace("-", "").trim();
        return new Address(clean(dto.street()), clean(dto.number()), clean(dto.complement()),
                clean(dto.district()), clean(dto.city()), clean(dto.state()), zip);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String clean(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
