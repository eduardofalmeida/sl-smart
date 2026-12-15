package com.slsmart.customers.repository;

import com.slsmart.customers.domain.Customer;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    Optional<Customer> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<Customer> findByTenantIdAndDocument(UUID tenantId, String document);

    Optional<Customer> findFirstByTenantIdAndPhoneOrderByActiveDescUpdatedAtDesc(UUID tenantId, String phone);

    @Query("""
            select c from Customer c
            where c.tenantId = :tenantId and c.phone in :phones
            order by c.active desc, c.updatedAt desc
            """)
    List<Customer> findByTenantIdAndPhoneIn(@Param("tenantId") UUID tenantId,
                                            @Param("phones") Collection<String> phones);

    boolean existsByTenantIdAndDocument(UUID tenantId, String document);

    boolean existsByTenantIdAndDocumentAndIdNot(UUID tenantId, String document, UUID id);

    List<Customer> findByTenantIdAndMarketingConsentTrueAndActiveTrue(UUID tenantId);

    /**
     * {@code search} e {@code digits} vazios significam “sem filtro”. Nulo no {@code LIKE} chega ao
     * PostgreSQL como bytea e a listagem inteira falha.
     */
    @Query("""
            select c from Customer c
            where c.tenantId = :tenantId
              and (:active is null or c.active = :active)
              and (:search = '' or lower(c.name) like :search
                   or lower(coalesce(c.email, '')) like :search
                   or (:digits <> '' and (coalesce(c.document, '') like concat('%', :digits, '%')
                        or coalesce(c.phone, '') like concat('%', :digits, '%'))))
            """)
    Page<Customer> search(@Param("tenantId") UUID tenantId, @Param("search") String search,
                          @Param("digits") String digits, @Param("active") Boolean active, Pageable pageable);
}
