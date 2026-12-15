package com.slsmart.identity.repository;

import com.slsmart.identity.domain.RoleDefinition;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleDefinitionRepository extends JpaRepository<RoleDefinition, String> {
}
