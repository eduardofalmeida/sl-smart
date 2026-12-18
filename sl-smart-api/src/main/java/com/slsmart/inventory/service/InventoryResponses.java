package com.slsmart.inventory.service;

import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.inventory.domain.PurchaseOrder;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockCount;
import com.slsmart.inventory.domain.StockLot;
import com.slsmart.inventory.domain.StockMovement;
import com.slsmart.inventory.domain.StockTransfer;
import com.slsmart.inventory.domain.Supplier;
import com.slsmart.inventory.dto.BalanceResponse;
import com.slsmart.inventory.dto.CountResponse;
import com.slsmart.inventory.dto.LotResponse;
import com.slsmart.inventory.dto.MovementResponse;
import com.slsmart.inventory.dto.PurchaseOrderResponse;
import com.slsmart.inventory.dto.SupplierResponse;
import com.slsmart.inventory.dto.TransferResponse;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.tenant.dto.StoreSummary;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

final class InventoryResponses {

    private InventoryResponses() {
    }

    static BalanceResponse balance(StockableVariant variant, StockBalance balance, List<StockLot> lots) {
        BigDecimal qty = balance == null ? BigDecimal.ZERO.setScale(3) : balance.getQuantity();
        BigDecimal reserved = balance == null ? BigDecimal.ZERO.setScale(3) : balance.getReservedQuantity();
        BigDecimal avg = balance == null ? BigDecimal.ZERO.setScale(2) : balance.getAvgCost();
        boolean low = variant.minStock() != null && qty.compareTo(variant.minStock()) <= 0;
        List<LotResponse> lotRows = lots.stream()
                .filter(lot -> lot.getQuantity().compareTo(BigDecimal.ZERO) > 0)
                .map(lot -> new LotResponse(lot.getId(), lot.getLotCode(), lot.getExpiryDate(), lot.getQuantity()))
                .toList();
        return new BalanceResponse(variant.variantId(), variant.productId(), variant.productName(),
                variant.variantName(), variant.displayName(), variant.code(), variant.unit(), qty, reserved,
                qty.subtract(reserved), avg, variant.minStock(), low,
                balance == null ? null : balance.getUpdatedAt(), lotRows);
    }

    static MovementResponse movement(StockMovement movement, String displayName) {
        return new MovementResponse(movement.getId(), movement.getStoreId(), movement.getVariantId(), displayName,
                movement.getDirection(), movement.getReason(), movement.getQuantity(), movement.getUnitCost(),
                movement.getBalanceAfter(), movement.getAvgCostAfter(), movement.getLotId(), movement.getLotCode(),
                movement.getExpiryDate(), movement.getReferenceType(), movement.getReferenceId(), movement.getNotes(),
                movement.getCreatedAt());
    }

    static TransferResponse transfer(StockTransfer transfer, Map<UUID, String> storeNames,
                                     Function<UUID, String> variantName) {
        return new TransferResponse(transfer.getId(), transfer.getNumber(), transfer.getOriginStoreId(),
                storeNames.get(transfer.getOriginStoreId()), transfer.getDestinationStoreId(),
                storeNames.get(transfer.getDestinationStoreId()), transfer.getStatus(), transfer.getNotes(),
                transfer.getItems().stream()
                        .map(item -> new TransferResponse.Item(item.getId(), item.getVariantId(),
                                variantName.apply(item.getVariantId()), item.getQuantity(), item.getLotId()))
                        .toList(),
                transfer.getCreatedAt(), transfer.getUpdatedAt(), transfer.getVersion());
    }

    static CountResponse count(StockCount count, Function<UUID, String> variantName) {
        return new CountResponse(count.getId(), count.getNumber(), count.getStoreId(), count.getStatus(),
                count.getNotes(), count.getCountedAt(),
                count.getItems().stream()
                        .map(item -> new CountResponse.Item(item.getId(), item.getVariantId(),
                                variantName.apply(item.getVariantId()), item.getExpectedQuantity(),
                                item.getCountedQuantity()))
                        .toList(),
                count.getCreatedAt(), count.getUpdatedAt(), count.getVersion());
    }

    static SupplierResponse supplier(Supplier supplier, AddressMapper addresses) {
        return new SupplierResponse(supplier.getId(), supplier.getName(), supplier.getTradeName(),
                supplier.getDocument(), supplier.getEmail(), supplier.getPhone(), supplier.getNotes(),
                addresses.toDto(supplier.getAddress()), supplier.isActive(), supplier.getCreatedAt(),
                supplier.getUpdatedAt(), supplier.getVersion());
    }

    static PurchaseOrderResponse purchase(PurchaseOrder order, String supplierName, Function<UUID, String> variantName) {
        return new PurchaseOrderResponse(order.getId(), order.getNumber(), order.getStoreId(), order.getSupplierId(),
                supplierName, order.getStatus(), order.getExpectedDate(), order.getNotes(),
                order.getItems().stream()
                        .map(item -> new PurchaseOrderResponse.Item(item.getId(), item.getVariantId(),
                                variantName.apply(item.getVariantId()), item.getQuantity(), item.getUnitCost(),
                                item.getReceivedQuantity(), item.getPurchaseUnit(), item.getPurchaseFactor()))
                        .toList(),
                order.getCreatedAt(), order.getUpdatedAt(), order.getVersion());
    }

    static Map<UUID, String> storeNames(List<StoreSummary> stores) {
        return stores.stream().collect(Collectors.toMap(StoreSummary::id, StoreSummary::name));
    }
}
