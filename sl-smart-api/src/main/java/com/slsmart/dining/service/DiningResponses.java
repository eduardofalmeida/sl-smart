package com.slsmart.dining.service;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabItemAddon;
import com.slsmart.dining.dto.DiningTableResponse;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.sales.dto.SaleResponse;
import java.util.UUID;

final class DiningResponses {

    private DiningResponses() {
    }

    static DiningTableResponse table(DiningTable table, Tab openTab) {
        return new DiningTableResponse(table.getId(), table.getStoreId(), table.getName(), table.getSeats(),
                table.getStatus(), table.getPosX(), table.getPosY(), table.isActive(), table.getQrToken(),
                openTab == null ? null : openTab.getId(), openTab == null ? null : openTab.getNumber(),
                table.getUpdatedAt(), table.getVersion());
    }

    static TabResponse tab(Tab tab, String tableName, SaleResponse sale) {
        return new TabResponse(tab.getId(), tab.getStoreId(), tab.getType(), tab.getStatus(), tab.getNumber(),
                tab.getDiningTableId(), tableName, tab.getOpenedBy(), tab.getGuestName(), tab.getCardCode(),
                tab.getQrToken(), tab.getCovers(), tab.getNotes(), tab.getCustomerDocument(), tab.subtotal(),
                tab.getDiscountAmount(), tab.getSurchargeAmount(), tab.total(),
                tab.getItems().stream().map(DiningResponses::item).toList(), sale, tab.getCreatedAt(),
                tab.getUpdatedAt(), tab.getClosedAt(), tab.getVersion());
    }

    static TabResponse.Item item(TabItem item) {
        return new TabResponse.Item(item.getId(), item.getVariantId(), item.getProductId(), item.getDisplayName(),
                item.getQuantity(), item.getUnitPrice(), item.getAddonTotal(), item.getLineTotal(), item.getNotes(),
                item.getStatus(), item.isSendToKitchen(), item.isAlerted(), item.isBilled(), item.getSentAt(),
                item.getAddons().stream().map(DiningResponses::addon).toList());
    }

    static TabResponse.Addon addon(TabItemAddon addon) {
        return new TabResponse.Addon(addon.getAddonId(), addon.getName(), addon.getPrice());
    }

    static UUID tableId(Tab tab) {
        return tab.getDiningTableId();
    }
}
