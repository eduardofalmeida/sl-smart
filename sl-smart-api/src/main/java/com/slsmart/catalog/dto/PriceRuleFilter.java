package com.slsmart.catalog.dto;

import jakarta.validation.constraints.Size;

public record PriceRuleFilter(@Size(max = 80) String search, Boolean active) {
}
