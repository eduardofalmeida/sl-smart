package com.slsmart.customers.repository;

import com.slsmart.customers.domain.CampaignSend;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampaignSendRepository extends JpaRepository<CampaignSend, UUID> {
}
