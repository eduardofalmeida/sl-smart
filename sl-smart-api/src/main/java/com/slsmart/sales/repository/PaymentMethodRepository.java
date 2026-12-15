package com.slsmart.sales.repository;

import com.slsmart.sales.domain.PaymentMethod;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, UUID> {

    Optional<PaymentMethod> findByIdAndTenantId(UUID id, UUID tenantId);

    List<PaymentMethod> findByTenantIdOrderBySortOrderAscNameAsc(UUID tenantId);

    long countByTenantId(UUID tenantId);

    @Query("""
            select count(m) > 0 from PaymentMethod m
            where m.tenantId = :tenantId and lower(m.name) = lower(:name) and (:ignoreId is null or m.id <> :ignoreId)
            """)
    boolean nameInUse(@Param("tenantId") UUID tenantId, @Param("name") String name, @Param("ignoreId") UUID ignoreId);
}
