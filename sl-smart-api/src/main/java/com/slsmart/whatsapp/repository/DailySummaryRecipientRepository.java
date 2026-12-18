package com.slsmart.whatsapp.repository;

import com.slsmart.whatsapp.domain.DailySummaryRecipient;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DailySummaryRecipientRepository extends JpaRepository<DailySummaryRecipient, UUID> {

    List<DailySummaryRecipient> findByStoreIdOrderByNameAsc(UUID storeId);

    List<DailySummaryRecipient> findByStoreIdAndActiveTrueOrderByNameAsc(UUID storeId);

    Optional<DailySummaryRecipient> findByIdAndStoreId(UUID id, UUID storeId);

    boolean existsByStoreIdAndPhoneAndIdNot(UUID storeId, String phone, UUID id);

    boolean existsByStoreIdAndPhone(UUID storeId, String phone);
}
