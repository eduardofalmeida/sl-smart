package com.slsmart.fiscal.dto;

import com.slsmart.fiscal.domain.FiscalKind;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record FiscalIssueRequest(@NotNull UUID saleId, @NotNull FiscalKind kind) {
}
