package com.slsmart.delivery.domain;

public enum DeliveryStatus {
    NEW,
    ACCEPTED,
    PREPARING,
    READY,
    DISPATCHED,
    DELIVERED,
    REJECTED,
    CANCELLED;

    public boolean open() {
        return this != DELIVERED && this != REJECTED && this != CANCELLED;
    }

    /**
     * Etapa anterior para a qual o pedido pode voltar (D-123). Só há retorno seguro depois do aceite: voltar para
     * {@code NEW} desfaria tickets e estoque, e pedidos encerrados não mudam mais.
     */
    public DeliveryStatus previousStep() {
        return switch (this) {
            case PREPARING -> ACCEPTED;
            case READY -> PREPARING;
            case DISPATCHED -> READY;
            default -> null;
        };
    }

    public boolean cancellable() {
        return this == NEW || this == ACCEPTED || this == PREPARING || this == READY;
    }
}
