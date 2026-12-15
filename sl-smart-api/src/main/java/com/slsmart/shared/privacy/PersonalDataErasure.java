package com.slsmart.shared.privacy;

import java.util.List;

/**
 * Pedido de apagar cópias de dado pessoal do titular no tenant corrente.
 * Os tokens são telefone, documento ou e-mail já normalizados, capturados antes da anonimização.
 */
public record PersonalDataErasure(List<String> tokens) {

    public PersonalDataErasure {
        tokens = tokens == null ? List.of() : List.copyOf(tokens);
    }
}
