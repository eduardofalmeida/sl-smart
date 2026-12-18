package com.slsmart.inventory.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PurchaseXmlPreviewResponse(
        String accessKey,
        String supplierName,
        String supplierDocument,
        UUID matchedSupplierId,
        boolean allItemsMatched,
        List<Item> items,
        UUID purchaseOrderId,
        String message) {

    public record Item(
            String code,
            String ean,
            String description,
            BigDecimal quantity,
            BigDecimal unitCost,
            UUID matchedVariantId,
            String unit,
            @io.swagger.v3.oas.annotations.media.Schema(
                    description = "A unidade da nota é a embalagem de compra da variação (CX, FD): o recebimento converte (D-126).")
            boolean packaged) {
    }
}
