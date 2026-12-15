package com.slsmart.audit.repository;

import com.slsmart.audit.domain.AuditLog;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {

    @Query("""
            select a from AuditLog a
            where a.tenantId = :tenantId
              and a.createdAt >= :from and a.createdAt < :to
              and (:storeId is null and function('app_store_allowed', a.storeId) = true or a.storeId = :storeId)
            order by a.createdAt desc
            """)
    List<AuditLog> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                @Param("from") Instant from, @Param("to") Instant to, Pageable pageable);
}
