package com.slsmart.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Identificador UUID atribuído pela aplicação, datas de criação/alteração (UTC, via Clock) e
 * versão para lock otimista. {@code version} nulo indica entidade nova.
 */
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @Id
    private UUID id;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected BaseEntity() {
        this.id = UUID.randomUUID();
    }

    /**
     * Marca a entidade como alterada para o lock otimista (ex.: mudança só em coleções filhas,
     * que o Hibernate não incrementa na raiz).
     */
    protected void touch() {
        this.updatedAt = this.updatedAt == null ? Instant.EPOCH : this.updatedAt.minusNanos(1);
    }
}
