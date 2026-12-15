package com.slsmart.identity.repository;

import com.slsmart.identity.domain.AppUser;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, UUID>, JpaSpecificationExecutor<AppUser> {

    /** Busca global por e-mail (login). Só retorna resultados em modo sistema. */
    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByIdAndTenantId(UUID id, UUID tenantId);

    @Query("""
            select count(distinct u) from AppUser u join u.roles r
            where u.tenantId = :tenantId and u.status = com.slsmart.identity.domain.UserStatus.ACTIVE
              and r.roleCode = 'OWNER'
            """)
    long countActiveOwners(@Param("tenantId") UUID tenantId);

    @Query(value = "select app_email_in_use(:email, :ignoreUserId)", nativeQuery = true)
    boolean emailInUse(@Param("email") String email, @Param("ignoreUserId") UUID ignoreUserId);

    @Query("""
            select u.id from AppUser u join u.roles r
            where u.tenantId = :tenantId and u.status = com.slsmart.identity.domain.UserStatus.ACTIVE
              and r.roleCode = 'OWNER'
            order by u.createdAt
            """)
    List<UUID> findActiveOwnerIds(@Param("tenantId") UUID tenantId);

    long countByTenantIdAndStatus(UUID tenantId, com.slsmart.identity.domain.UserStatus status);

    /** Lista da ficha da empresa. Só enxerga o tenant em modo sistema. */
    List<AppUser> findByTenantIdOrderByFullNameAsc(UUID tenantId);
}
