package com.slsmart.dining.service;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabItem;
import com.slsmart.dining.domain.TabItemAddon;
import com.slsmart.dining.dto.DiningTableResponse;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.cash.domain.CashSession;
import com.slsmart.sales.dto.SaleResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

final class DiningResponses {

    private DiningResponses() {
    }

    /** Mesa com as comandas abertas nela, da mais antiga para a mais nova (D-125). */
    static DiningTableResponse table(DiningTable table, List<Tab> openTabs) {
        List<Tab> open = openTabs == null ? List.of() : openTabs;
        Tab first = open.isEmpty() ? null : open.get(0);
        BigDecimal total = open.stream().map(Tab::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new DiningTableResponse(table.getId(), table.getStoreId(), table.getName(), table.getSeats(),
                table.getStatus(), table.getPosX(), table.getPosY(), table.isActive(), table.getQrToken(),
                first == null ? null : first.getId(), first == null ? null : first.getNumber(), open.size(),
                CashSession.money(total),
                open.stream().map(tab -> new DiningTableResponse.OpenTab(tab.getId(), tab.getNumber(),
                        tab.getGuestName(), tab.getStatus(), tab.total())).toList(),
                table.getUpdatedAt(), table.getVersion());
    }

    static TabResponse tab(Tab tab, String tableName, SaleResponse sale) {
        return tab(tab, tableName, null, sale);
    }

    static TabResponse tab(Tab tab, String tableName, String customerName, SaleResponse sale) {
        return new TabResponse(tab.getId(), tab.getStoreId(), tab.getType(), tab.getStatus(), tab.getNumber(),
                tab.getDiningTableId(), tableName, tab.getOpenedBy(), tab.getGuestName(), tab.getCardCode(),
                tab.getQrToken(), tab.getCovers(), tab.getNotes(), tab.getCustomerDocument(), tab.getCustomerId(),
                tab.getCustomerId() == null ? null : customerName, tab.subtotal(),
                tab.getDiscountAmount(), tab.getSurchargeAmount(), tab.getServiceFeePercent(), tab.isServiceFeeWaived(),
                tab.getServiceFeeReason(), tab.serviceFee(), tab.total(),
                tab.getItems().stream().map(DiningResponses::item).toList(), sale, tab.getCreatedAt(),
                tab.getUpdatedAt(), tab.getClosedAt(), tab.getVersion());
    }

    static TabResponse.Item item(TabItem item) {
        return new TabResponse.Item(item.getId(), item.getVariantId(), item.getProductId(), item.getDisplayName(),
                item.getQuantity(), item.getUnitPrice(), item.getAddonTotal(), item.getLineTotal(), item.getNotes(),
                item.getStatus(), item.isSendToKitchen(), item.isAlerted(), item.isBilled(), item.isServiceFeeExempt(),
                item.getSentAt(),
                item.getAddons().stream().map(DiningResponses::addon).toList());
    }

    static TabResponse.Addon addon(TabItemAddon addon) {
        return new TabResponse.Addon(addon.getAddonId(), addon.getName(), addon.getPrice());
    }

    static UUID tableId(Tab tab) {
        return tab.getDiningTableId();
    }
}
