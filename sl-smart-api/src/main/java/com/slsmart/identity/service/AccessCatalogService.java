package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.PermissionDefinition;
import com.slsmart.identity.domain.PermissionEffect;
import com.slsmart.identity.domain.RoleDefinition;
import com.slsmart.identity.dto.PermissionResponse;
import com.slsmart.identity.dto.RoleResponse;
import com.slsmart.identity.repository.PermissionDefinitionRepository;
import com.slsmart.identity.repository.RoleDefinitionRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Catálogo de papéis e permissões (mantido por migrations, imutável em tempo de execução) e cálculo das
 * permissões efetivas: padrão dos papéis + concessões individuais − revogações individuais.
 * O proprietário (OWNER) possui sempre todas as permissões.
 */
@Service
public class AccessCatalogService {

    private final RoleDefinitionRepository roleRepository;
    private final PermissionDefinitionRepository permissionRepository;
    private volatile Catalog catalog;

    public AccessCatalogService(RoleDefinitionRepository roleRepository,
                                PermissionDefinitionRepository permissionRepository) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
    }

    record Catalog(List<RoleResponse> roles, List<PermissionResponse> permissions,
                   Map<String, Set<String>> roleDefaults, Set<String> allPermissions) {
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> roles() {
        return catalog().roles();
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> permissions() {
        return catalog().permissions();
    }

    @Transactional(readOnly = true)
    public boolean isKnownRole(String code) {
        return catalog().roleDefaults().containsKey(code);
    }

    @Transactional(readOnly = true)
    public boolean isKnownPermission(String code) {
        return catalog().allPermissions().contains(code);
    }

    @Transactional(readOnly = true)
    public Set<String> effectivePermissions(Collection<String> roles, Map<String, PermissionEffect> overrides) {
        Catalog current = catalog();
        if (roles.contains(AppUser.OWNER_ROLE)) {
            return new TreeSet<>(current.allPermissions());
        }
        Set<String> effective = new TreeSet<>();
        roles.forEach(role -> effective.addAll(current.roleDefaults().getOrDefault(role, Set.of())));
        overrides.forEach((code, effect) -> {
            if (effect == PermissionEffect.GRANT) {
                effective.add(code);
            } else {
                effective.remove(code);
            }
        });
        effective.retainAll(current.allPermissions());
        return effective;
    }

    private Catalog catalog() {
        Catalog loaded = catalog;
        if (loaded == null) {
            loaded = load();
            catalog = loaded;
        }
        return loaded;
    }

    private Catalog load() {
        List<RoleDefinition> roles = roleRepository.findAll().stream()
                .sorted(Comparator.comparingInt(RoleDefinition::getSortOrder)).toList();
        List<PermissionDefinition> permissions = permissionRepository.findAll().stream()
                .sorted(Comparator.comparingInt(PermissionDefinition::getSortOrder)).toList();
        Map<String, Set<String>> defaults = roles.stream().collect(Collectors.toUnmodifiableMap(
                RoleDefinition::getCode,
                role -> role.getPermissions().stream().map(PermissionDefinition::getCode)
                        .collect(Collectors.toUnmodifiableSet())));
        List<RoleResponse> roleResponses = roles.stream()
                .map(role -> new RoleResponse(role.getCode(), role.getName(), role.getDescription(),
                        role.getPermissions().stream()
                                .sorted(Comparator.comparingInt(PermissionDefinition::getSortOrder))
                                .map(PermissionDefinition::getCode).toList()))
                .toList();
        List<PermissionResponse> permissionResponses = permissions.stream()
                .map(p -> new PermissionResponse(p.getCode(), p.getModule(), p.getName(), p.getDescription()))
                .toList();
        Set<String> all = permissions.stream().map(PermissionDefinition::getCode)
                .collect(Collectors.toUnmodifiableSet());
        return new Catalog(roleResponses, permissionResponses, defaults, all);
    }
}
