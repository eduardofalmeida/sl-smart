package com.slsmart.inventory.service;

import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockLot;
import com.slsmart.inventory.dto.BalanceResponse;
import com.slsmart.inventory.dto.ExpiringLotResponse;
import com.slsmart.inventory.dto.StockAlertResponse;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockLotRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockQueryService {

    private static final int EXPIRY_WINDOW_DAYS = 7;

    private final CatalogStockQuery catalog;
    private final StockBalanceRepository balances;
    private final StockLotRepository lots;
    private final StoreService storeService;
    private final Clock clock;

    public StockQueryService(CatalogStockQuery catalog, StockBalanceRepository balances, StockLotRepository lots,
                             StoreService storeService, Clock clock) {
        this.catalog = catalog;
        this.balances = balances;
        this.lots = lots;
        this.storeService = storeService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<BalanceResponse> listBalances(String search, boolean alertsOnly, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, Map.of(), Sort.unsorted());
        if (alertsOnly) {
            Page<StockBalance> low = balances.lowStock(storeId, likePattern(search), page);
            return new PageResponse<>(balancesOf(storeId, low.getContent()), low.getNumber(), low.getSize(),
                    low.getTotalElements(), low.getTotalPages());
        }
        Page<StockableVariant> variants = catalog.searchTracked(search, page);
        return new PageResponse<>(toBalances(storeId, variants.getContent()), variants.getNumber(), variants.getSize(),
                variants.getTotalElements(), variants.getTotalPages());
    }

    private List<BalanceResponse> toBalances(UUID storeId, List<StockableVariant> variants) {
        List<UUID> ids = variants.stream().map(StockableVariant::variantId).toList();
        Map<UUID, StockBalance> byVariant = ids.isEmpty() ? Map.of()
                : balances.findByStoreIdAndVariantIdIn(storeId, ids).stream()
                .collect(Collectors.toMap(StockBalance::getVariantId, Function.identity()));
        List<StockLot> lotRows = ids.isEmpty() ? List.of()
                : lots.findByStoreIdAndVariantIdInAndQuantityGreaterThanOrderByExpiryDateAscCreatedAtAsc(
                        storeId, ids, BigDecimal.ZERO);
        Map<UUID, List<StockLot>> lotsByVariant = lotRows.stream().collect(Collectors.groupingBy(StockLot::getVariantId));
        return variants.stream()
                .map(variant -> InventoryResponses.balance(variant, byVariant.get(variant.variantId()),
                        lotsByVariant.getOrDefault(variant.variantId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public StockAlertResponse alerts() {
        UUID storeId = StoreContext.requireStoreId();
        List<StockBalance> lowBalances = balances.lowStock(storeId, null, PageRequest.of(0, 500)).getContent();
        LocalDate today = LocalDate.ofInstant(clock.instant(), storeService.timezoneOf(storeId));
        LocalDate until = today.plusDays(EXPIRY_WINDOW_DAYS);
        List<StockLot> expiringLots = lots
                .findByStoreIdAndQuantityGreaterThanAndExpiryDateLessThanEqualOrderByExpiryDateAsc(
                        storeId, BigDecimal.ZERO, until);
        Set<UUID> ids = new HashSet<>();
        lowBalances.forEach(row -> ids.add(row.getVariantId()));
        expiringLots.forEach(row -> ids.add(row.getVariantId()));
        Map<UUID, StockableVariant> variants = ids.isEmpty() ? Map.of()
                : catalog.findByIds(ids).stream()
                .collect(Collectors.toMap(StockableVariant::variantId, Function.identity()));
        List<BalanceResponse> low = balancesOf(storeId, lowBalances);
        List<ExpiringLotResponse> expiring = expiringLots.stream()
                .map(lot -> {
                    StockableVariant variant = variants.get(lot.getVariantId());
                    String name = variant == null ? lot.getVariantId().toString() : variant.displayName();
                    return new ExpiringLotResponse(lot.getId(), lot.getVariantId(), name, lot.getLotCode(),
                            lot.getExpiryDate(), lot.getQuantity(), lot.getExpiryDate().isBefore(today));
                })
                .toList();
        return new StockAlertResponse(low, expiring);
    }

    private List<BalanceResponse> balancesOf(UUID storeId, List<StockBalance> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> ids = rows.stream().map(StockBalance::getVariantId).collect(Collectors.toSet());
        Map<UUID, StockableVariant> variants = catalog.findByIds(ids).stream()
                .collect(Collectors.toMap(StockableVariant::variantId, Function.identity()));
        return toBalances(storeId, rows.stream().map(row -> variants.get(row.getVariantId())).filter(Objects::nonNull)
                .toList());
    }

    /** Padrão {@code %termo%} em minúsculas: aplicar {@code lower} num parâmetro nulo quebra no PostgreSQL. */
    static String likePattern(String search) {
        return search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase(java.util.Locale.ROOT) + "%";
    }

    Map<UUID, String> names(Set<UUID> variantIds) {
        return catalog.findByIds(variantIds).stream()
                .collect(Collectors.toMap(StockableVariant::variantId, StockableVariant::displayName));
    }
}
