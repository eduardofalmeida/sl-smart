package com.slsmart.catalog.domain;

import com.slsmart.media.domain.ImageFormat;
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
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Produto do catálogo da empresa (raiz do agregado: variações, combo, adicionais, tags e imagens). */
@Entity
@Table(name = "product")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "category_id", nullable = false)
    private UUID categoryId;

    @Column(nullable = false)
    private String name;

    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ProductType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MeasureUnit unit;

    @Column(nullable = false)
    private boolean sellable;

    @Column(name = "track_stock", nullable = false)
    private boolean trackStock;

    @Column(name = "min_stock")
    private BigDecimal minStock;

    @Column(name = "age_restricted", nullable = false)
    private boolean ageRestricted;

    @Column(name = "send_to_kitchen", nullable = false)
    private boolean sendToKitchen;

    @Column(name = "kitchen_station_code")
    private String kitchenStationCode;

    @Column(name = "service_fee_exempt", nullable = false)
    private boolean serviceFeeExempt;

    private String ncm;

    private String cest;

    private String cfop;

    @Column(nullable = false)
    private boolean active;

    @ElementCollection
    @CollectionTable(name = "product_tag", joinColumns = @JoinColumn(name = "product_id"))
    private Set<ProductTag> tags = new HashSet<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<ProductVariant> variants = new ArrayList<>();

    @OneToMany(mappedBy = "comboProduct", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<ComboItem> comboItems = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "product_addon_group_link", joinColumns = @JoinColumn(name = "product_id"))
    @OrderBy("sortOrder")
    private List<AddonGroupLink> addonGroups = new ArrayList<>();

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<ProductImage> images = new ArrayList<>();

    public Product(UUID tenantId, ProductType type, ProductDetails details) {
        this.tenantId = tenantId;
        this.type = type;
        this.active = true;
        update(details);
    }

    public void update(ProductDetails details) {
        this.categoryId = details.categoryId();
        this.name = details.name();
        this.description = details.description();
        this.unit = details.unit();
        this.sellable = details.sellable();
        this.trackStock = details.trackStock();
        this.minStock = details.minStock();
        this.ageRestricted = details.ageRestricted();
        this.sendToKitchen = details.sendToKitchen();
        this.kitchenStationCode = details.kitchenStationCode();
        this.serviceFeeExempt = details.serviceFeeExempt();
        this.ncm = details.ncm();
        this.cest = details.cest();
        this.cfop = details.cfop();
    }

    public boolean isCombo() {
        return type == ProductType.COMBO;
    }

    // ---- Tags -----------------------------------------------------------------------------------

    public Set<String> tagValues() {
        return tags.stream().map(ProductTag::getTag).collect(Collectors.toUnmodifiableSet());
    }

    public void replaceTags(Collection<String> values) {
        Set<String> wanted = Set.copyOf(values);
        tags.removeIf(tag -> !wanted.contains(tag.getTag()));
        wanted.forEach(tag -> tags.add(new ProductTag(tenantId, tag)));
    }

    // ---- Variações ------------------------------------------------------------------------------

    public ProductVariant addVariant() {
        ProductVariant variant = new ProductVariant(this);
        variants.add(variant);
        return variant;
    }

    public Optional<ProductVariant> findVariant(UUID variantId) {
        return variants.stream().filter(v -> v.getId().equals(variantId)).findFirst();
    }

    public void removeVariant(ProductVariant variant) {
        variants.remove(variant);
    }

    // ---- Combo ----------------------------------------------------------------------------------

    /** Sincroniza os componentes do combo (variação → quantidade, na ordem informada). */
    public void replaceComboItems(LinkedHashMap<UUID, BigDecimal> items) {
        comboItems.removeIf(item -> !items.containsKey(item.getVariantId()));
        Map<UUID, ComboItem> existing = comboItems.stream()
                .collect(Collectors.toMap(ComboItem::getVariantId, item -> item));
        int order = 0;
        for (Map.Entry<UUID, BigDecimal> entry : items.entrySet()) {
            ComboItem item = existing.get(entry.getKey());
            if (item == null) {
                comboItems.add(new ComboItem(this, entry.getKey(), entry.getValue(), order));
            } else {
                item.update(entry.getValue(), order);
            }
            order++;
        }
    }

    // ---- Adicionais -----------------------------------------------------------------------------

    public List<UUID> addonGroupIds() {
        return addonGroups.stream().map(AddonGroupLink::getGroupId).toList();
    }

    public void replaceAddonGroups(List<UUID> groupIds) {
        if (addonGroupIds().equals(groupIds)) {
            return;
        }
        addonGroups.clear();
        for (int i = 0; i < groupIds.size(); i++) {
            addonGroups.add(new AddonGroupLink(tenantId, groupIds.get(i), i));
        }
    }

    // ---- Imagens --------------------------------------------------------------------------------

    public ProductImage addImage(UUID mediaId, ImageFormat format, int width, int height, Instant createdAt) {
        int nextOrder = images.stream().mapToInt(ProductImage::getSortOrder).max().orElse(-1) + 1;
        ProductImage image = new ProductImage(this, mediaId, format, width, height, nextOrder, createdAt);
        images.add(image);
        return image;
    }

    public Optional<ProductImage> findImage(UUID imageId) {
        return images.stream().filter(image -> image.getId().equals(imageId)).findFirst();
    }

    public void removeImage(ProductImage image) {
        images.remove(image);
    }

    /** Define a ordem das imagens; {@code orderedIds} deve conter exatamente as imagens do produto. */
    public void reorderImages(List<UUID> orderedIds) {
        for (int i = 0; i < orderedIds.size(); i++) {
            int order = i;
            findImage(orderedIds.get(i)).ifPresent(image -> image.reorder(order));
        }
        images.sort((a, b) -> Integer.compare(a.getSortOrder(), b.getSortOrder()));
    }

    // ---- Estado ---------------------------------------------------------------------------------

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    /** Garante incremento de versão mesmo quando só variações ou filhos mudam. */
    public void markUpdated() {
        touch();
    }
}
