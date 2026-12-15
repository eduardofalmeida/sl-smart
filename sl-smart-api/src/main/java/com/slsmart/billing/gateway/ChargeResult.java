package com.slsmart.billing.gateway;

public record ChargeResult(boolean paid, String reference, String message) {
}
