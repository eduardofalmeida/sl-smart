package com.slsmart.catalog.domain;

import com.slsmart.media.domain.ImageFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Foto do produto. A primeira (menor ordem) é a principal. */
@Entity
@Table(name = "product_image")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductImage {

    @Id
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, updatable = false)
    private Product product;

    @Column(name = "media_id", nullable = false, updatable = false)
    private UUID mediaId;

    @Column(name = "format", nullable = false, updatable = false)
    private String formatExtension;

    @Column(nullable = false, updatable = false)
    private int width;

    @Column(nullable = false, updatable = false)
    private int height;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @SuppressWarnings("java:S107")
    ProductImage(Product product, UUID mediaId, ImageFormat format, int width, int height, int sortOrder,
                 Instant createdAt) {
        this.id = UUID.randomUUID();
        this.tenantId = product.getTenantId();
        this.product = product;
        this.mediaId = mediaId;
        this.formatExtension = format.extension();
        this.width = width;
        this.height = height;
        this.sortOrder = sortOrder;
        this.createdAt = createdAt;
    }

    public ImageFormat format() {
        return ImageFormat.fromExtension(formatExtension).orElseThrow();
    }

    void reorder(int sortOrder) {
        this.sortOrder = sortOrder;
    }
}
