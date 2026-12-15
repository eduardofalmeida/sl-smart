package com.slsmart.inventory.dto;

import java.util.List;

public record StockAlertResponse(List<BalanceResponse> lowStock, List<ExpiringLotResponse> expiringLots) {
}
