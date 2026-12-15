package com.slsmart.customers.repository;

import com.slsmart.customers.domain.CreditKind;
import com.slsmart.customers.domain.CustomerCredit;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerCreditRepository extends JpaRepository<CustomerCredit, UUID> {

    List<CustomerCredit> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    Optional<CustomerCredit> findBySaleIdAndKind(UUID saleId, CreditKind kind);

    @Query("select coalesce(sum(c.amount), 0) from CustomerCredit c where c.customerId = :customerId")
    BigDecimal balanceOf(@Param("customerId") UUID customerId);
}
