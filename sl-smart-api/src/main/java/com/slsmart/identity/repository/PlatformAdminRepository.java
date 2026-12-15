package com.slsmart.identity.repository;

import com.slsmart.identity.domain.PlatformAdmin;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Acessível somente em modo sistema (Row Level Security). */
public interface PlatformAdminRepository extends JpaRepository<PlatformAdmin, UUID> {

    Optional<PlatformAdmin> findByEmail(String email);

    long countByActiveTrue();
}
