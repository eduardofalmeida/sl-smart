package com.slsmart.dining.dto;

import java.math.BigDecimal;

public record ServiceFeeSettingsResponse(boolean enabled, BigDecimal percent) {
}
