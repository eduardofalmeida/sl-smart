package com.slsmart.reports.repository;

import com.slsmart.reports.domain.SaleReview;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SaleReviewRepository extends JpaRepository<SaleReview, UUID> {

    Optional<SaleReview> findBySaleId(UUID saleId);

    boolean existsBySaleId(UUID saleId);
}
