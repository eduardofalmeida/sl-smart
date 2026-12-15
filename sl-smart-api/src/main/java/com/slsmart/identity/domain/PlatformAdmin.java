package com.slsmart.identity.domain;

import com.slsmart.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Administrador da plataforma SaaS. Não pertence a nenhum tenant; visível apenas em modo sistema. */
@Entity
@Table(name = "platform_admin")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlatformAdmin extends BaseEntity {

    @Column(nullable = false)
    private String email;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(nullable = false)
    private boolean active;

    @Embedded
    private LoginCredentials credentials;

    public PlatformAdmin(String email, String fullName, LoginCredentials credentials) {
        this.email = email;
        this.fullName = fullName;
        this.credentials = credentials;
        this.active = true;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }
}
