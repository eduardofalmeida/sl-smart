package com.slsmart.shared.postal;

/** Endereço público devolvido pela consulta de CEP. */
public record PostalAddress(
        String zipCode,
        String street,
        String complement,
        String district,
        String city,
        String state) {
}
