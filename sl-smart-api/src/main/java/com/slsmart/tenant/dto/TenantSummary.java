package com.slsmart.tenant.dto;

import com.slsmart.tenant.domain.TenantStatus;
import java.util.UUID;

public record TenantSummary(UUID id, String tradeName, TenantStatus status) {
}
