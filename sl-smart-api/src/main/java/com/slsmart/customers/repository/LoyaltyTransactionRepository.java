package com.slsmart.customers.repository;

import com.slsmart.customers.domain.LoyaltyKind;
import com.slsmart.customers.domain.LoyaltyTransaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoyaltyTransactionRepository extends JpaRepository<LoyaltyTransaction, UUID> {

    List<LoyaltyTransaction> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    List<LoyaltyTransaction> findBySaleId(UUID saleId);

    Optional<LoyaltyTransaction> findBySaleIdAndKind(UUID saleId, LoyaltyKind kind);
}
