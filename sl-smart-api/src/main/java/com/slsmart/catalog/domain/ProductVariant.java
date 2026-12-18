package com.slsmart.catalog.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/**
 * Item vendável (e estocável) de um produto: código, códigos de barras, preço e custo próprios.
 * Produtos sem variações têm uma única variação sem nome.
 */
@Entity
@Table(name = "product_variant")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductVariant {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    private String name;

    private String code;

    @Column(name = "sale_price", nullable = false)
    private BigDecimal salePrice;

    @Column(name = "cost_price")
    private BigDecimal costPrice;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Embalagem de compra (D-126): 1 {@code purchaseUnit} = {@code purchaseFactor} unidades de estoque. */
    @Enumerated(EnumType.STRING)
    @Column(name = "purchase_unit", length = 3)
    private MeasureUnit purchaseUnit;

    @Column(name = "purchase_factor")
    private BigDecimal purchaseFactor;

    @ElementCollection
    @CollectionTable(name = "product_barcode", joinColumns = @JoinColumn(name = "variant_id"))
    private Set<Barcode> barcodes = new HashSet<>();

    @OneToMany(mappedBy = "variant", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<RecipeItem> recipe = new ArrayList<>();

    ProductVariant(Product product) {
        this.id = UUID.randomUUID();
        this.tenantId = product.getTenantId();
        this.product = product;
        this.active = true;
    }

    public void update(String name, String code, BigDecimal salePrice, BigDecimal costPrice, boolean active,
                       int sortOrder) {
        this.name = name;
        this.code = code;
        this.salePrice = salePrice;
        this.costPrice = costPrice;
        this.active = active;
        this.sortOrder = sortOrder;
    }

    public void configurePurchase(MeasureUnit unit, BigDecimal factor) {
        boolean set = unit != null && factor != null && factor.signum() > 0;
        this.purchaseUnit = set ? unit : null;
        this.purchaseFactor = set ? factor : null;
    }

    /** Libera nome e código para que outra variação do mesmo produto possa assumi-los na mesma operação. */
    public void releaseIdentifiers(boolean releaseName, boolean releaseCode) {
        if (releaseName) {
            this.name = "~" + id;
        }
        if (releaseCode) {
            this.code = null;
        }
    }

    public Set<String> barcodeValues() {
        return barcodes.stream().map(Barcode::getCode).collect(Collectors.toUnmodifiableSet());
    }

    /** Sincroniza os códigos de barras sem recriar os que permanecem. */
    public void replaceBarcodes(Collection<String> codes) {
        Set<String> wanted = Set.copyOf(codes);
        barcodes.removeIf(barcode -> !wanted.contains(barcode.getCode()));
        wanted.forEach(code -> barcodes.add(new Barcode(tenantId, code)));
    }

    /** Sincroniza a ficha técnica (ingrediente → quantidade, na ordem informada). */
    public void replaceRecipe(LinkedHashMap<UUID, RecipeLine> items) {
        recipe.removeIf(item -> !items.containsKey(item.getIngredientVariantId()));
        Map<UUID, RecipeItem> existing = recipe.stream()
                .collect(Collectors.toMap(RecipeItem::getIngredientVariantId, item -> item));
        int order = 0;
        for (Map.Entry<UUID, RecipeLine> entry : items.entrySet()) {
            RecipeItem item = existing.get(entry.getKey());
            if (item == null) {
                recipe.add(new RecipeItem(this, entry.getKey(), entry.getValue(), order));
            } else {
                item.update(entry.getValue(), order);
            }
            order++;
        }
    }

    public void clearChildren() {
        barcodes.clear();
        recipe.clear();
    }

    public boolean hasRecipe() {
        return !recipe.isEmpty();
    }
}
