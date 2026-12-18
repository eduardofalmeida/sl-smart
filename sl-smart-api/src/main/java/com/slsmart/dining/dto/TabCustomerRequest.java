package com.slsmart.dining.dto;

import java.util.UUID;

/** Vincula ({@code customerId} preenchido) ou desvincula ({@code null}) o cliente da comanda. */
public record TabCustomerRequest(UUID customerId) {
}
