package com.slsmart.kitchen.repository;

import com.slsmart.kitchen.domain.KitchenItemStatus;
import com.slsmart.kitchen.domain.KitchenTicket;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface KitchenTicketRepository extends JpaRepository<KitchenTicket, UUID> {

    Optional<KitchenTicket> findByIdAndStoreId(UUID id, UUID storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from KitchenTicket t where t.id = :id")
    Optional<KitchenTicket> lockById(@Param("id") UUID id);

    List<KitchenTicket> findByStoreIdOrderByCreatedAtDesc(UUID storeId);

    List<KitchenTicket> findByStoreIdAndStationIdOrderByCreatedAtDesc(UUID storeId, UUID stationId);

    @Query("""
            select t from KitchenTicket t
            where t.storeId = :storeId
              and (:stationId is null or t.stationId = :stationId)
              and exists (
                    select 1 from KitchenTicketItem i
                    where i.ticket = t and i.status in :open
              )
            order by t.createdAt desc
            """)
    List<KitchenTicket> board(@Param("storeId") UUID storeId, @Param("stationId") UUID stationId,
                              @Param("open") java.util.Collection<KitchenItemStatus> open, Pageable pageable);

    List<KitchenTicket> findByItems_TabItemId(UUID tabItemId);
}
