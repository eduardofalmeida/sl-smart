package com.slsmart.sales.repository;

import com.slsmart.sales.domain.PosFavorite;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PosFavoriteRepository extends JpaRepository<PosFavorite, PosFavorite.Key> {

    List<PosFavorite> findByUserIdOrderBySortOrderAsc(UUID userId);

    void deleteByUserIdAndVariantId(UUID userId, UUID variantId);
}
