package com.slsmart.customers.dto;

import java.util.UUID;

/** Ficha reduzida para quem opera o balcão sem permissão de cadastro. */
public record CustomerPickerResponse(UUID id, String name, String phoneHint, boolean active) {
}
