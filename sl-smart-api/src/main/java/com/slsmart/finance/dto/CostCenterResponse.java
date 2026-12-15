package com.slsmart.finance.dto;

import java.util.UUID;

public record CostCenterResponse(UUID id, String code, String name, boolean active, Long version) {
}
