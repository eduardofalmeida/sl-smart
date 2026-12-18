package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.VariantSupplier;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VariantSupplierRepository extends JpaRepository<VariantSupplier, UUID> {

    List<VariantSupplier> findByVariantIdOrderByPreferredDescCreatedAtAsc(UUID variantId);

    Optional<VariantSupplier> findByVariantIdAndSupplierId(UUID variantId, UUID supplierId);

    List<VariantSupplier> findByVariantIdInAndPreferredTrue(Collection<UUID> variantIds);

    boolean existsByVariantIdAndPreferredTrue(UUID variantId);
}
