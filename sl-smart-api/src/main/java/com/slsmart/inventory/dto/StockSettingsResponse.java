package com.slsmart.inventory.dto;

import com.slsmart.tenant.domain.StockShortagePolicy;

public record StockSettingsResponse(StockShortagePolicy shortagePolicy) {
}
