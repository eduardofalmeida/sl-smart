package com.slsmart.finance.dto;

import com.slsmart.finance.domain.CategoryKind;
import java.util.UUID;

public record FinancialCategoryResponse(UUID id, String code, String name, CategoryKind kind, boolean active, Long version) {
}
