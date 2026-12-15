package com.slsmart.delivery.repository;

import com.slsmart.delivery.domain.DeliveryOrder;
import com.slsmart.delivery.domain.DeliveryStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface DeliveryOrderRepository extends JpaRepository<DeliveryOrder, UUID> {

    List<DeliveryOrder> findByStoreIdOrderByCreatedAtDesc(UUID storeId);

    List<DeliveryOrder> findByStoreIdAndStatusInOrderByCreatedAtDesc(UUID storeId, Collection<DeliveryStatus> statuses,
                                                                     Pageable pageable);

    List<DeliveryOrder> findByStoreIdAndStatusOrderByCreatedAtDesc(UUID storeId, DeliveryStatus status,
                                                                   Pageable pageable);

    Optional<DeliveryOrder> findByStoreIdAndTrackingCode(UUID storeId, String trackingCode);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update DeliveryOrder o
            set o.customerName = 'Cliente anonimizado',
                o.customerPhone = '0000000000',
                o.customerDocument = null,
                o.zipCode = null,
                o.street = null,
                o.addressNumber = null,
                o.complement = null,
                o.district = null,
                o.city = null,
                o.state = null,
                o.notes = null
            where o.tenantId = :tenantId
              and (o.customerPhone = :token or o.customerDocument = :token
                   or locate(:token, o.customerPhone) > 0
                   or locate(:token, coalesce(o.customerDocument, '')) > 0
                   or locate(:token, coalesce(o.notes, '')) > 0)
            """)
    int redactPersonalData(@Param("tenantId") UUID tenantId, @Param("token") String token);

    @Query("""
            select o from DeliveryOrder o
            where o.storeId = :storeId
              and o.createdAt >= :since
              and (
                   o.customerPhone = :raw
                or o.customerPhone = :digits
                or o.customerPhone = concat('+', :digits)
                or o.customerPhone = :withCountry
                or o.customerPhone = concat('+', :withCountry)
              )
            order by o.createdAt desc
            """)
    List<DeliveryOrder> findRecentByPhone(@Param("storeId") UUID storeId,
                                          @Param("raw") String raw,
                                          @Param("digits") String digits,
                                          @Param("withCountry") String withCountry,
                                          @Param("since") java.time.Instant since,
                                          org.springframework.data.domain.Pageable pageable);

    Optional<DeliveryOrder> findByIdAndStoreId(UUID id, UUID storeId);

    boolean existsByStoreIdAndZoneId(UUID storeId, UUID zoneId);

    boolean existsByStoreIdAndCourierId(UUID storeId, UUID courierId);

    boolean existsByStoreIdAndCouponId(UUID storeId, UUID couponId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from DeliveryOrder o where o.id = :id")
    Optional<DeliveryOrder> lockById(@Param("id") UUID id);

    @Query("""
            select count(o) from DeliveryOrder o
            where o.tenantId = :tenantId
              and o.status in (com.slsmart.delivery.domain.DeliveryStatus.NEW,
                               com.slsmart.delivery.domain.DeliveryStatus.ACCEPTED,
                               com.slsmart.delivery.domain.DeliveryStatus.PREPARING,
                               com.slsmart.delivery.domain.DeliveryStatus.READY,
                               com.slsmart.delivery.domain.DeliveryStatus.DISPATCHED)
              and (:storeId is null and function('app_store_allowed', o.storeId) = true or o.storeId = :storeId)
            """)
    long countOpen(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);

    @Query("""
            select o from DeliveryOrder o
            where o.tenantId = :tenantId
              and o.createdAt >= :from and o.createdAt < :to
              and (:storeId is null and function('app_store_allowed', o.storeId) = true or o.storeId = :storeId)
            order by o.createdAt desc
            """)
    List<DeliveryOrder> listInPeriod(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId,
                                     @Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
                                     org.springframework.data.domain.Pageable pageable);
}
