package com.slsmart.shared.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Endereço brasileiro. CEP com 8 dígitos (máscara aceita) e UF com 2 letras maiúsculas. */
public record AddressDto(
        @Size(max = 160) String street,
        @Size(max = 20) String number,
        @Size(max = 80) String complement,
        @Size(max = 80) String district,
        @Size(max = 80) String city,
        @Pattern(regexp = "^(AC|AL|AP|AM|BA|CE|DF|ES|GO|MA|MT|MS|MG|PA|PB|PR|PE|PI|RJ|RN|RS|RO|RR|SC|SP|SE|TO)$",
                message = "UF inválida.") String state,
        @Pattern(regexp = "^\\d{5}-?\\d{3}$", message = "CEP inválido.") String zipCode) {
}
