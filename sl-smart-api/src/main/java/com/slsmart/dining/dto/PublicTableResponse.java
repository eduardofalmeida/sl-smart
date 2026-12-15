package com.slsmart.dining.dto;

import com.slsmart.catalog.dto.StoreItem;
import java.util.List;
import java.util.UUID;

public record PublicTableResponse(
        UUID tableId,
        String tableName,
        String qrToken,
        String storeSlug,
        String storeName,
        UUID openTabId,
        String openTabNumber,
        List<StoreItem> menu) {
}
