package com.slsmart.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LotResponse(UUID id, String lotCode, LocalDate expiryDate, BigDecimal quantity) {
}
