package com.slsmart.shared.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Detalhe de erro associado a um campo ou regra.
 *
 * @param field   caminho do campo (ex.: {@code items[0].quantity}); nulo para erros globais
 * @param message mensagem legível ao usuário
 * @param code    identificador da restrição violada (ex.: {@code NotBlank})
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorDetail(String field, String message, String code) {
}
