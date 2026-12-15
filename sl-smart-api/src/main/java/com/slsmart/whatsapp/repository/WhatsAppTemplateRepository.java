package com.slsmart.whatsapp.repository;

import com.slsmart.whatsapp.domain.WhatsAppTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WhatsAppTemplateRepository extends JpaRepository<WhatsAppTemplate, UUID> {

    List<WhatsAppTemplate> findByStoreIdOrderByCodeAsc(UUID storeId);

    Optional<WhatsAppTemplate> findByStoreIdAndCode(UUID storeId, String code);

    Optional<WhatsAppTemplate> findByIdAndStoreId(UUID id, UUID storeId);

    long countByStoreId(UUID storeId);
}
