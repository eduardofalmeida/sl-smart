package com.slsmart.cash.domain;

/** Sentido do movimento no gaveteiro: crédito aumenta o esperado; débito diminui. */
public enum CashMovementType {
    OPENING(true),
    SUPPLY(true),
    WITHDRAW(false),
    SALE_CASH(true),
    SALE_REFUND(false);

    private final boolean credit;

    CashMovementType(boolean credit) {
        this.credit = credit;
    }

    public boolean credit() {
        return credit;
    }
}
