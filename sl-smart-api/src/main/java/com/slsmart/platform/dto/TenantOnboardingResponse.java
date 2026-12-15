package com.slsmart.platform.dto;

import com.slsmart.tenant.dto.CompanyResponse;
import java.util.UUID;

public record TenantOnboardingResponse(CompanyResponse company, UUID storeId, UUID ownerId) {
}
