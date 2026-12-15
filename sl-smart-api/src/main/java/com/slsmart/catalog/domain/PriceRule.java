package com.slsmart.catalog.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Promoção ou happy hour: desconto sobre o preço da loja, com vigência, alvos e lojas. */
@Entity
@Table(name = "price_rule")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PriceRule extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", nullable = false)
    private DiscountType discountType;

    @Column(name = "discount_value", nullable = false)
    private BigDecimal discountValue;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "days_of_week", nullable = false)
    private short daysOfWeek;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @Column(nullable = false)
    private boolean active;

    @OneToMany(mappedBy = "rule", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PriceRuleTarget> targets = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "price_rule_store", joinColumns = @JoinColumn(name = "rule_id"))
    private Set<PriceRuleStore> stores = new HashSet<>();

    public PriceRule(UUID tenantId) {
        this.tenantId = tenantId;
        this.active = true;
    }

    @SuppressWarnings("java:S107")
    public void update(String name, String description, DiscountType discountType, BigDecimal discountValue,
                       PriceSchedule schedule) {
        this.name = name;
        this.description = description;
        this.discountType = discountType;
        this.discountValue = discountValue;
        this.startDate = schedule.startDate();
        this.endDate = schedule.endDate();
        this.daysOfWeek = (short) schedule.daysMask();
        this.startTime = schedule.startTime();
        this.endTime = schedule.endTime();
    }

    public PriceSchedule schedule() {
        return new PriceSchedule(startDate, endDate, daysOfWeek, startTime, endTime);
    }

    /** Sincroniza os alvos sem recriar os que permanecem. */
    public void replaceTargets(Collection<TargetRef> wanted) {
        Set<TargetRef> desired = Set.copyOf(wanted);
        targets.removeIf(target -> !desired.contains(new TargetRef(target.kind(), target.targetId())));
        Set<TargetRef> existing = targets.stream()
                .map(target -> new TargetRef(target.kind(), target.targetId()))
                .collect(Collectors.toSet());
        wanted.stream().filter(ref -> !existing.contains(ref))
                .forEach(ref -> targets.add(new PriceRuleTarget(this, ref.kind(), ref.id())));
    }

    public Set<UUID> storeIds() {
        return stores.stream().map(PriceRuleStore::getStoreId).collect(Collectors.toUnmodifiableSet());
    }

    /** Lojas da promoção; vazio significa todas as lojas da empresa. */
    public void replaceStores(Collection<UUID> storeIds) {
        Set<UUID> wanted = Set.copyOf(storeIds);
        stores.removeIf(store -> !wanted.contains(store.getStoreId()));
        wanted.forEach(id -> stores.add(new PriceRuleStore(tenantId, id)));
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public record TargetRef(PriceRuleTarget.Kind kind, UUID id) {
    }
}
