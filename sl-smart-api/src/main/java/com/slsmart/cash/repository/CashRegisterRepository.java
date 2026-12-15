package com.slsmart.cash.repository;

import com.slsmart.cash.domain.CashRegister;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CashRegisterRepository extends JpaRepository<CashRegister, UUID> {

    Optional<CashRegister> findByIdAndStoreId(UUID id, UUID storeId);

    List<CashRegister> findByStoreIdOrderByNameAsc(UUID storeId);

    @Query("""
            select count(r) > 0 from CashRegister r
            where r.storeId = :storeId and lower(r.name) = lower(:name) and (:ignoreId is null or r.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("storeId") UUID storeId, @Param("name") String name, @Param("ignoreId") UUID ignoreId);
}
