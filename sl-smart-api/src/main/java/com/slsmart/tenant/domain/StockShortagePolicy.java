package com.slsmart.tenant.domain;

/** O que a venda faz quando falta insumo no estoque (D-126). */
public enum StockShortagePolicy {
    /** Avisa o operador e vende; o saldo pode ficar negativo. Padrão. */
    WARN,
    /** Recusa a venda. */
    BLOCK,
    /** Vende sem avisar; o saldo pode ficar negativo. */
    IGNORE
}
