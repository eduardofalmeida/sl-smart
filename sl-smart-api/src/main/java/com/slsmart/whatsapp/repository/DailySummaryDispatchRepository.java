package com.slsmart.whatsapp.repository;

import com.slsmart.whatsapp.domain.DailySummaryDispatch;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DailySummaryDispatchRepository extends JpaRepository<DailySummaryDispatch, UUID> {

    /**
     * Registra o envio; o automático só entra uma vez por loja, dia, modelo e destinatário
     * (índice único parcial). Devolve 0 quando o automático já tinha sido feito.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into daily_summary_dispatch (id, tenant_id, store_id, business_date, model, recipient_id,
                                                destination, trigger_kind, created_by, created_at)
            values (:id, :tenantId, :storeId, :businessDate, :model, :recipientId, :destination, :triggerKind,
                    :createdBy, :createdAt)
            on conflict (tenant_id, store_id, business_date, model, recipient_id) where trigger_kind = 'AUTO'
            do nothing
            """, nativeQuery = true)
    int register(@Param("id") UUID id, @Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                 @Param("businessDate") LocalDate businessDate, @Param("model") String model,
                 @Param("recipientId") UUID recipientId, @Param("destination") String destination,
                 @Param("triggerKind") String triggerKind, @Param("createdBy") UUID createdBy,
                 @Param("createdAt") Instant createdAt);

    @Modifying
    @Query(value = "update daily_summary_dispatch set notification_id = :notificationId where id = :id",
            nativeQuery = true)
    int linkNotification(@Param("id") UUID id, @Param("notificationId") UUID notificationId);

    List<DailySummaryDispatch> findByStoreIdOrderByCreatedAtDesc(UUID storeId, Pageable pageable);
}
