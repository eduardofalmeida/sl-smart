package com.slsmart.kitchen.repository;

import com.slsmart.kitchen.domain.KitchenStation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface KitchenStationRepository extends JpaRepository<KitchenStation, UUID> {

    Optional<KitchenStation> findByIdAndStoreId(UUID id, UUID storeId);

    List<KitchenStation> findByStoreIdOrderBySortOrderAscNameAsc(UUID storeId);

    long countByStoreId(UUID storeId);

    Optional<KitchenStation> findFirstByStoreIdAndActiveTrueOrderBySortOrderAscNameAsc(UUID storeId);

    @Query("""
            select count(s) > 0 from KitchenStation s
            where s.storeId = :storeId and lower(s.name) = lower(:name) and (:ignoreId is null or s.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("storeId") UUID storeId, @Param("name") String name, @Param("ignoreId") UUID ignoreId);

    @Query("""
            select count(s) > 0 from KitchenStation s
            where s.storeId = :storeId and lower(s.code) = lower(:code) and (:ignoreId is null or s.id <> :ignoreId)
            """)
    boolean codeInUse(@Param("storeId") UUID storeId, @Param("code") String code, @Param("ignoreId") UUID ignoreId);
}
