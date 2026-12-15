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

    public boolean cancellable() {
        return this == NEW || this == ACCEPTED || this == PREPARING || this == READY;
    }
}
