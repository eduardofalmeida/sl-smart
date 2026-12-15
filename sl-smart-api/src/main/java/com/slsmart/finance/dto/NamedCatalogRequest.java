package com.slsmart.finance.dto;

import com.slsmart.finance.domain.CategoryKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record NamedCatalogRequest(
        @NotBlank @Pattern(regexp = "^[A-Z0-9_]{2,30}$", message = "Use código em maiúsculas, números e underscore.")
        String code,
        @NotBlank @Size(max = 80) String name,
        CategoryKind kind) {
}
