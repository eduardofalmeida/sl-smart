package com.slsmart.inventory.domain;

/** Motivo da movimentação. {@code SALE}/{@code SALE_RETURN} são do PDV; {@code RESERVE}/{@code RELEASE} do delivery. */
public enum StockReason {
    PURCHASE(MovementDirection.IN, true),
    BONUS(MovementDirection.IN, true),
    ADJUSTMENT_IN(MovementDirection.IN, true),
    TRANSFER_IN(MovementDirection.IN, false),
    COUNT_IN(MovementDirection.IN, false),
    LOSS(MovementDirection.OUT, true),
    CONSUMPTION(MovementDirection.OUT, true),
    ADJUSTMENT_OUT(MovementDirection.OUT, true),
    TRANSFER_OUT(MovementDirection.OUT, false),
    COUNT_OUT(MovementDirection.OUT, false),
    SALE(MovementDirection.OUT, false),
    SALE_RETURN(MovementDirection.IN, false),
    RESERVE(MovementDirection.OUT, false),
    RELEASE(MovementDirection.IN, false);

    private final MovementDirection direction;
    private final boolean manual;

    StockReason(MovementDirection direction, boolean manual) {
        this.direction = direction;
        this.manual = manual;
    }

    public MovementDirection direction() {
        return direction;
    }

    public boolean manual() {
        return manual;
    }
}
