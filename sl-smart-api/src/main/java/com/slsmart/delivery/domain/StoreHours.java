package com.slsmart.delivery.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "store_hours")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreHours extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private short weekday;

    @Column(name = "open_time")
    private LocalTime openTime;

    @Column(name = "close_time")
    private LocalTime closeTime;

    @Column(nullable = false)
    private boolean closed;

    public StoreHours(UUID tenantId, UUID storeId, int weekday) {
        this.tenantId = tenantId;
        this.storeId = storeId;
        this.weekday = (short) weekday;
        this.closed = false;
    }

    public void update(LocalTime openTime, LocalTime closeTime, boolean closed) {
        this.openTime = openTime;
        this.closeTime = closeTime;
        this.closed = closed;
        touch();
    }
}
