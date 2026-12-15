package com.slsmart.fiscal.repository;

import com.slsmart.fiscal.domain.FiscalDocument;
import com.slsmart.fiscal.domain.FiscalKind;
import com.slsmart.fiscal.domain.FiscalStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FiscalDocumentRepository extends JpaRepository<FiscalDocument, UUID> {

    Optional<FiscalDocument> findByIdAndStoreId(UUID id, UUID storeId);

    Page<FiscalDocument> findByStoreId(UUID storeId, Pageable pageable);

    boolean existsBySaleIdAndKindAndStatus(UUID saleId, FiscalKind kind, FiscalStatus status);

    boolean existsByStoreIdAndKindAndSeriesAndNumber(UUID storeId, FiscalKind kind, int series, int number);

    @Query("""
            select coalesce(max(d.number), 0) from FiscalDocument d
            where d.storeId = :storeId and d.kind = :kind and d.series = :series
            """)
    int maxNumber(@Param("storeId") UUID storeId, @Param("kind") FiscalKind kind, @Param("series") int series);
}
