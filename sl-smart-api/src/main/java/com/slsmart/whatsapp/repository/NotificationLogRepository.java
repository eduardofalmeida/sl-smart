package com.slsmart.whatsapp.repository;

import com.slsmart.whatsapp.domain.NotificationLog;
import com.slsmart.whatsapp.domain.NotificationStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    Page<NotificationLog> findByStoreIdOrderByCreatedAtDesc(UUID storeId, Pageable pageable);

    Page<NotificationLog> findByStoreIdAndStatusOrderByCreatedAtDesc(UUID storeId, NotificationStatus status,
                                                                     Pageable pageable);

    Optional<NotificationLog> findByIdAndStoreId(UUID id, UUID storeId);

    List<NotificationLog> findByStatusAndNextRetryAtLessThanEqual(NotificationStatus status, Instant at);

    long countByStoreIdAndStatus(UUID storeId, NotificationStatus status);

    @Query("""
            select count(n) from NotificationLog n
            where n.storeId = :storeId and n.status = :status and n.createdAt >= :since
            """)
    long countByStoreIdAndStatusSince(@Param("storeId") UUID storeId, @Param("status") NotificationStatus status,
                                      @Param("since") Instant since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update NotificationLog n
            set n.destination = '0000000000', n.body = '[redigido]'
            where n.tenantId = :tenantId
              and (n.destination = :token or locate(:token, n.destination) > 0 or locate(:token, n.body) > 0)
            """)
    int redactPersonalData(@Param("tenantId") UUID tenantId, @Param("token") String token);
}
