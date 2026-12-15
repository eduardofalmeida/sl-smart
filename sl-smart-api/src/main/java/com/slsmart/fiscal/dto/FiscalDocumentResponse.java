package com.slsmart.fiscal.dto;

import com.slsmart.fiscal.domain.FiscalKind;
import com.slsmart.fiscal.domain.FiscalStatus;
import java.time.Instant;
import java.util.UUID;

public record FiscalDocumentResponse(
        UUID id,
        UUID saleId,
        FiscalKind kind,
        FiscalStatus status,
        int number,
        int series,
        String accessKey,
        String protocol,
        String xml,
        boolean mock,
        boolean valid,
        String cancelReason,
        Instant createdAt,
        Instant updatedAt,
        Long version) {
}
