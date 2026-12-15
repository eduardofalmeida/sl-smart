package com.slsmart.delivery.repository;

import com.slsmart.delivery.domain.Coupon;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRepository extends JpaRepository<Coupon, UUID> {

    List<Coupon> findByStoreIdOrderByCodeAsc(UUID storeId);

    Optional<Coupon> findByStoreIdAndCodeIgnoreCase(UUID storeId, String code);

    Optional<Coupon> findByIdAndStoreId(UUID id, UUID storeId);

    boolean existsByStoreIdAndCodeIgnoreCaseAndIdNot(UUID storeId, String code, UUID id);
}
