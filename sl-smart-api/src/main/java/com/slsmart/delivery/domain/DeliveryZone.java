package com.slsmart.delivery.domain;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.shared.domain.AuditableEntity;
import com.slsmart.shared.validation.Normalizers;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "delivery_zone")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryZone extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private BigDecimal fee;

    @Column(name = "min_order_amount", nullable = false)
    private BigDecimal minOrderAmount;

    @Column(name = "eta_minutes", nullable = false)
    private int etaMinutes;

    @Column(name = "postal_prefixes", nullable = false)
    private String postalPrefixes;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public DeliveryZone(UUID tenantId, UUID storeId, String name, BigDecimal fee, BigDecimal minOrder, int etaMinutes,
                        String postalPrefixes, boolean active, int sortOrder) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        apply(name, fee, minOrder, etaMinutes, postalPrefixes, active, sortOrder);
    }

    public void update(String name, BigDecimal fee, BigDecimal minOrder, int etaMinutes, String postalPrefixes,
                       boolean active, int sortOrder) {
        apply(name, fee, minOrder, etaMinutes, postalPrefixes, active, sortOrder);
        touch();
    }

    public boolean matches(String zip) {
        if (zip == null || zip.isBlank()) {
            return false;
        }
        String compact = zip.replaceAll("\\D", "");
        return prefixes().stream().anyMatch(prefix -> compact.startsWith(prefix.replaceAll("\\D", "")));
    }

    public List<String> prefixes() {
        return Arrays.stream(postalPrefixes.split("[,;\\s]+")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private void apply(String name, BigDecimal fee, BigDecimal minOrder, int etaMinutes, String postalPrefixes,
                       boolean active, int sortOrder) {
        this.name = Normalizers.text(name);
        this.fee = CashSession.money(fee == null ? BigDecimal.ZERO : fee);
        this.minOrderAmount = CashSession.money(minOrder == null ? BigDecimal.ZERO : minOrder);
        this.etaMinutes = etaMinutes;
        this.postalPrefixes = Normalizers.text(postalPrefixes) == null ? "" : postalPrefixes.trim();
        this.active = active;
        this.sortOrder = sortOrder;
    }
}
