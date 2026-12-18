package com.slsmart.inventory.service;

import com.slsmart.catalog.dto.StockableVariant;
import com.slsmart.catalog.service.CatalogStockQuery;
import com.slsmart.inventory.domain.MovementDirection;
import com.slsmart.inventory.domain.StockBalance;
import com.slsmart.inventory.domain.StockLot;
import com.slsmart.inventory.domain.StockMovement;
import com.slsmart.inventory.domain.StockReason;
import com.slsmart.inventory.repository.StockBalanceRepository;
import com.slsmart.inventory.repository.StockLotRepository;
import com.slsmart.inventory.repository.StockMovementRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.StockShortagePolicy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Único caminho de escrita de saldo (D-027). Trava o saldo da variação na loja, registra movimento
 * imutável e atualiza lotes (FIFO na saída sem lote informado).
 */
@Service
public class StockLedger {

    static final String REF_MANUAL = "MANUAL";

    private final StockBalanceRepository balances;
    private final StockLotRepository lots;
    private final StockMovementRepository movements;
    private final CatalogStockQuery catalog;
    private final StockSettingsService settings;
    private final Clock clock;

    public StockLedger(StockBalanceRepository balances, StockLotRepository lots, StockMovementRepository movements,
                       CatalogStockQuery catalog, StockSettingsService settings, Clock clock) {
        this.settings = settings;
        this.balances = balances;
        this.lots = lots;
        this.movements = movements;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Transactional
    public List<StockMovement> applyAll(List<LedgerCommand> commands) {
        return commands.stream()
                .sorted(Comparator.comparing(LedgerCommand::variantId).thenComparing(LedgerCommand::storeId))
                .map(this::apply)
                .toList();
    }

    /**
     * Baixa de venda conforme a regra da loja para insumo insuficiente (D-126): BLOCK recusa a venda; WARN
     * vende e devolve os avisos; IGNORE vende calado. Nas duas últimas o saldo pode ficar negativo.
     */
    @Transactional
    public List<String> applySale(UUID storeId, List<LedgerCommand> commands) {
        StockShortagePolicy policy = settings.policy(storeId);
        List<LedgerCommand> sorted = commands.stream()
                .sorted(Comparator.comparing(LedgerCommand::variantId).thenComparing(LedgerCommand::storeId))
                .toList();
        List<String> shortages = new ArrayList<>();
        for (LedgerCommand command : sorted) {
            StockableVariant variant = catalog.requireTracked(command.variantId());
            BigDecimal qty = command.quantity().setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP);
            BigDecimal available = lockBalance(command.storeId(), command.variantId()).available();
            if (available.compareTo(qty) < 0) {
                shortages.add(variant.displayName() + ": disponível " + plain(available) + ", necessário "
                        + plain(qty));
            }
        }
        if (!shortages.isEmpty() && policy == StockShortagePolicy.BLOCK) {
            throw new BusinessRuleException("Estoque insuficiente. " + String.join("; ", shortages) + ".");
        }
        sorted.forEach(command -> apply(command, policy != StockShortagePolicy.BLOCK));
        return policy == StockShortagePolicy.WARN ? shortages : List.of();
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    @Transactional
    public StockMovement apply(LedgerCommand command) {
        return apply(command, false);
    }

    private StockMovement apply(LedgerCommand command, boolean allowShortage) {
        StockableVariant variant = catalog.requireTracked(command.variantId());
        BigDecimal qty = command.quantity().setScale(StockBalance.QTY_SCALE, RoundingMode.HALF_UP);
        if (qty.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("A quantidade da movimentação deve ser maior que zero.");
        }
        StockBalance balance = lockBalance(command.storeId(), command.variantId());
        MovementDirection direction = command.reason().direction();
        String lotCode = Normalizers.text(command.lotCode());
        UUID usedLotId = null;
        String usedLotCode = lotCode;
        var expiry = command.expiryDate();

        if (direction == MovementDirection.OUT) {
            boolean shortageAllowed = allowShortage && command.reason() == StockReason.SALE;
            if (!shortageAllowed && balance.available().compareTo(qty) < 0) {
                throw new BusinessRuleException("Estoque insuficiente para \"" + variant.displayName()
                        + "\". Disponível: " + balance.available().stripTrailingZeros().toPlainString() + ".");
            }
            LotConsumption consumed = consumeLots(command.storeId(), command.variantId(), qty, command.lotId());
            usedLotId = consumed.lotId();
            usedLotCode = consumed.lotCode() != null ? consumed.lotCode() : lotCode;
            expiry = consumed.expiryDate() != null ? consumed.expiryDate() : expiry;
            balance.applyOutbound(qty);
        } else {
            if (command.lotId() != null) {
                throw new BusinessRuleException("Entrada não aceita lote existente; informe código e validade.");
            }
            if (lotCode != null) {
                StockLot lot = (command.expiryDate() == null
                        ? lots.lockMatchingWithoutExpiry(command.storeId(), command.variantId(), lotCode)
                        : lots.lockMatching(command.storeId(), command.variantId(), lotCode, command.expiryDate()))
                        .orElseGet(() -> lots.save(new StockLot(TenantContext.requireTenantId(), command.storeId(),
                                command.variantId(), lotCode, command.expiryDate())));
                lot.add(qty);
                usedLotId = lot.getId();
                usedLotCode = lot.getLotCode();
                expiry = lot.getExpiryDate();
            }
            BigDecimal unitCost = command.unitCost() != null ? command.unitCost() : variant.costPrice();
            balance.applyInbound(qty, unitCost);
        }

        balances.save(balance);
        StockMovement movement = new StockMovement(TenantContext.requireTenantId(), command.storeId(),
                command.variantId(), command.reason(), qty, command.unitCost(), balance.getQuantity(),
                balance.getAvgCost(), usedLotId, usedLotCode, expiry, command.referenceType(), command.referenceId(),
                Normalizers.text(command.notes()));
        return movements.save(movement);
    }

    private StockBalance lockBalance(UUID storeId, UUID variantId) {
        UUID tenantId = TenantContext.requireTenantId();
        balances.ensureExists(UUID.randomUUID(), tenantId, storeId, variantId, Instant.now(clock));
        return balances.lock(storeId, variantId)
                .orElseThrow(() -> new IllegalStateException("Saldo não encontrado após a criação."));
    }

    private LotConsumption consumeLots(UUID storeId, UUID variantId, BigDecimal qty, UUID lotId) {
        if (lotId != null) {
            StockLot lot = lots.lockById(lotId)
                    .orElseThrow(() -> new ResourceNotFoundException("Lote"));
            if (!lot.getStoreId().equals(storeId) || !lot.getVariantId().equals(variantId)) {
                throw new ResourceNotFoundException("Lote");
            }
            if (lot.getQuantity().compareTo(qty) < 0) {
                throw new BusinessRuleException("Quantidade maior que o saldo do lote " + lot.getLotCode() + ".");
            }
            lot.subtract(qty);
            return new LotConsumption(lot.getId(), lot.getLotCode(), lot.getExpiryDate());
        }
        List<StockLot> available = lots.lockAvailableFifo(storeId, variantId);
        BigDecimal remaining = qty;
        UUID firstLotId = null;
        String firstCode = null;
        java.time.LocalDate firstExpiry = null;
        List<StockLot> touched = new ArrayList<>();
        for (StockLot lot : available) {
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal take = remaining.min(lot.getQuantity());
            lot.subtract(take);
            remaining = remaining.subtract(take);
            touched.add(lot);
            if (firstLotId == null) {
                firstLotId = lot.getId();
                firstCode = lot.getLotCode();
                firstExpiry = lot.getExpiryDate();
            }
        }
        // remaining sai do saldo sem lote (D-030)
        if (touched.size() != 1) {
            return new LotConsumption(null, firstCode, firstExpiry);
        }
        return new LotConsumption(firstLotId, firstCode, firstExpiry);
    }

    private record LotConsumption(UUID lotId, String lotCode, java.time.LocalDate expiryDate) {
    }
}
