package com.slsmart.identity.domain;

import com.slsmart.shared.domain.AuditableEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.TenantId;

/** Usuário de uma empresa. O e-mail é único em toda a plataforma e identifica o login. */
@Entity
@Table(name = "app_user")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppUser extends AuditableEntity {

    public static final String OWNER_ROLE = "OWNER";

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private String email;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UserStatus status;

    @Embedded
    private LoginCredentials credentials;

    @ElementCollection
    @CollectionTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"))
    private Set<RoleAssignment> roles = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "user_permission", joinColumns = @JoinColumn(name = "user_id"))
    private Set<PermissionOverride> permissionOverrides = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "user_store", joinColumns = @JoinColumn(name = "user_id"))
    private Set<StoreAssignment> stores = new HashSet<>();

    @Column(name = "max_discount_percent")
    private BigDecimal maxDiscountPercent;

    @Column(name = "operation_pin_hash")
    private String operationPinHash;

    public AppUser(UUID tenantId, String email, String fullName, String phone, LoginCredentials credentials) {
        this.tenantId = tenantId;
        this.email = email;
        this.fullName = fullName;
        this.phone = phone;
        this.credentials = credentials;
        this.status = UserStatus.ACTIVE;
    }

    public void updateProfile(String fullName, String phone) {
        this.fullName = fullName;
        this.phone = phone;
    }

    public void assignAccess(Collection<String> roleCodes, Map<String, PermissionEffect> overrides,
                             Collection<UUID> storeIds) {
        roles.clear();
        roleCodes.forEach(code -> roles.add(new RoleAssignment(tenantId, code)));
        permissionOverrides.clear();
        overrides.forEach((code, effect) -> permissionOverrides.add(new PermissionOverride(tenantId, code, effect)));
        stores.clear();
        storeIds.forEach(id -> stores.add(new StoreAssignment(tenantId, id)));
    }

    public Set<String> roleCodes() {
        return roles.stream().map(RoleAssignment::getRoleCode).collect(Collectors.toUnmodifiableSet());
    }

    public Set<UUID> storeIds() {
        return stores.stream().map(StoreAssignment::getStoreId).collect(Collectors.toUnmodifiableSet());
    }

    public Map<String, PermissionEffect> overrides() {
        return permissionOverrides.stream().collect(Collectors.toUnmodifiableMap(
                PermissionOverride::getPermissionCode, PermissionOverride::getEffect));
    }

    public boolean isOwner() {
        return roleCodes().contains(OWNER_ROLE);
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public void activate() {
        this.status = UserStatus.ACTIVE;
    }

    public void deactivate() {
        this.status = UserStatus.INACTIVE;
    }

    public void updatePosSettings(BigDecimal maxDiscountPercent, String operationPinHash) {
        this.maxDiscountPercent = maxDiscountPercent;
        this.operationPinHash = operationPinHash;
    }

    public boolean hasOperationPin() {
        return operationPinHash != null;
    }
}
