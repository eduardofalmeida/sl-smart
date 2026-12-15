package com.slsmart.delivery.dto;

import jakarta.validation.constraints.NotNull;

/** Liga ou desliga o recebimento de pedidos no cardápio público. */
public record AcceptingOrdersRequest(boolean acceptingOrders, @NotNull Long version) {
}
