package com.slsmart.dining.repository;

import com.slsmart.dining.domain.DiningTable;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface DiningTableRepository extends JpaRepository<DiningTable, UUID> {

    Optional<DiningTable> findByIdAndStoreId(UUID id, UUID storeId);

    Optional<DiningTable> findByQrToken(String qrToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from DiningTable t where t.id = :id")
    Optional<DiningTable> lockById(@Param("id") UUID id);

    List<DiningTable> findByStoreIdOrderByNameAsc(UUID storeId);

    @Query("""
            select count(t) > 0 from DiningTable t
            where t.storeId = :storeId and lower(t.name) = lower(:name) and (:ignoreId is null or t.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("storeId") UUID storeId, @Param("name") String name, @Param("ignoreId") UUID ignoreId);

    @Query("select coalesce(max(t.posY), 0) from DiningTable t where t.storeId = :storeId")
    int maxPosY(@Param("storeId") UUID storeId);

    @Query("""
            select count(t) from DiningTable t
            where t.tenantId = :tenantId
              and t.status in (com.slsmart.dining.domain.TableStatus.OCCUPIED,
                               com.slsmart.dining.domain.TableStatus.AWAITING_PAYMENT)
              and (:storeId is null and function('app_store_allowed', t.storeId) = true or t.storeId = :storeId)
            """)
    long countOccupied(@Param("tenantId") UUID tenantId, @Param("storeId") UUID storeId);
}
