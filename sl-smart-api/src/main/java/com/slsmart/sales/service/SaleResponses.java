package com.slsmart.sales.service;

import com.slsmart.sales.domain.Payment;
import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.domain.SaleItem;
import com.slsmart.sales.dto.SaleResponse;
import java.util.List;

final class SaleResponses {

    private SaleResponses() {
    }

    static SaleResponse of(Sale sale) {
        return new SaleResponse(
                sale.getId(), sale.getStoreId(), sale.getSessionId(), sale.getTabId(), sale.getNumber(), sale.getStatus(),
                sale.getOperatorId(), sale.getCustomerId(), sale.getCustomerDocument(), sale.getNotes(), sale.getSubtotal(),
                sale.getDiscountAmount(), sale.getSurchargeAmount(), sale.getServiceFeeAmount(), sale.getWaiterId(),
                sale.getTotal(), sale.getChangeAmount(),
                sale.isStockApplied(), sale.getStockWarnings().isEmpty() ? null : List.copyOf(sale.getStockWarnings()),
                sale.getCancelledAt(), sale.getCancelReason(),
                sale.getItems().stream().map(SaleResponses::item).toList(),
                sale.getPayments().stream().map(SaleResponses::payment).toList(),
                sale.getCreatedAt(), sale.getUpdatedAt(), sale.getVersion());
    }

    private static SaleResponse.Item item(SaleItem item) {
        return new SaleResponse.Item(item.getId(), item.getVariantId(), item.getProductId(), item.getDisplayName(),
                item.getQuantity(), item.getUnitPrice(), item.getAddonTotal(), item.getLineTotal(), item.getNotes(),
                item.getAddons().stream()
                        .map(addon -> new SaleResponse.Addon(addon.getAddonId(), addon.getName(), addon.getPrice()))
                        .toList());
    }

    private static SaleResponse.PaymentLine payment(Payment payment) {
        return new SaleResponse.PaymentLine(payment.getId(), payment.getPaymentMethodId(), payment.getKind(),
                payment.getAmount(), payment.getReceivedAmount(), payment.getChangeAmount(), payment.getStatus(),
                payment.getExternalRef(), payment.getPspProvider());
    }

}
