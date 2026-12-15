package com.slsmart.inventory.repository;

import com.slsmart.inventory.domain.StockLot;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface StockLotRepository extends JpaRepository<StockLot, UUID> {

    List<StockLot> findByStoreIdAndVariantIdInAndQuantityGreaterThanOrderByExpiryDateAscCreatedAtAsc(
            UUID storeId, Collection<UUID> variantIds, java.math.BigDecimal minQuantity);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from StockLot l
            where l.storeId = :storeId and l.variantId = :variantId and l.quantity > 0
            order by case when l.expiryDate is null then 1 else 0 end, l.expiryDate, l.createdAt
            """)
    List<StockLot> lockAvailableFifo(@Param("storeId") UUID storeId, @Param("variantId") UUID variantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from StockLot l where l.id = :id")
    Optional<StockLot> lockById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from StockLot l
            where l.storeId = :storeId and l.variantId = :variantId and lower(l.lotCode) = lower(:lotCode)
              and l.expiryDate = :expiryDate
            """)
    Optional<StockLot> lockMatching(@Param("storeId") UUID storeId, @Param("variantId") UUID variantId,
                                    @Param("lotCode") String lotCode, @Param("expiryDate") LocalDate expiryDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from StockLot l
            where l.storeId = :storeId and l.variantId = :variantId and lower(l.lotCode) = lower(:lotCode)
              and l.expiryDate is null
            """)
    Optional<StockLot> lockMatchingWithoutExpiry(@Param("storeId") UUID storeId, @Param("variantId") UUID variantId,
                                                 @Param("lotCode") String lotCode);

    List<StockLot> findByStoreIdAndQuantityGreaterThanAndExpiryDateLessThanEqualOrderByExpiryDateAsc(
            UUID storeId, java.math.BigDecimal minQuantity, LocalDate until);
}
