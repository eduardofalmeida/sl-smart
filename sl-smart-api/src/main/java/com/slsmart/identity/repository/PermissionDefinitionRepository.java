package com.slsmart.identity.repository;

import com.slsmart.identity.domain.PermissionDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionDefinitionRepository extends JpaRepository<PermissionDefinition, String> {
}
