package com.slsmart.tenant.domain;

import com.slsmart.media.domain.ImageFormat;
import com.slsmart.shared.domain.Address;
import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

@Entity
@Table(name = "store")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Store extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StoreType type;

    private String document;

    private String email;

    private String phone;

    private String whatsapp;

    @Embedded
    private Address address;

    @Column(nullable = false)
    private String timezone;

    @Column(name = "primary_color")
    private String primaryColor;

    @Column(name = "logo_media_id")
    private UUID logoMediaId;

    @Column(name = "logo_format")
    private String logoFormat;

    @Column(nullable = false)
    private boolean active;

    public Store(UUID tenantId, String name, String slug, StoreType type, String timezone) {
        this.tenantId = tenantId;
        this.name = name;
        this.slug = slug;
        this.type = type;
        this.timezone = timezone;
        this.active = true;
    }

    @SuppressWarnings("java:S107")
    public void updateDetails(String name, String slug, StoreType type, String document, String email, String phone,
                              String whatsapp, Address address, String timezone, String primaryColor) {
        this.name = name;
        this.slug = slug;
        this.type = type;
        this.document = document;
        this.email = email;
        this.phone = phone;
        this.whatsapp = whatsapp;
        this.address = address;
        this.timezone = timezone;
        this.primaryColor = primaryColor;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public void setLogo(UUID mediaId, ImageFormat format) {
        this.logoMediaId = mediaId;
        this.logoFormat = format.extension();
    }

    public void clearLogo() {
        this.logoMediaId = null;
        this.logoFormat = null;
    }
}
