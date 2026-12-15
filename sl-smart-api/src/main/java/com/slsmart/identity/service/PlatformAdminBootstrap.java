package com.slsmart.identity.service;

import com.slsmart.identity.domain.LoginCredentials;
import com.slsmart.identity.domain.PlatformAdmin;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.identity.repository.PlatformAdminRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.config.SlSmartProperties;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.time.Clock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Cria o primeiro administrador da plataforma a partir de {@code SLSMART_BOOTSTRAP_ADMIN_*} quando ainda não
 * existe nenhum. A senha é provisória (troca obrigatória no primeiro acesso). Depois disso, as variáveis são
 * ignoradas e podem ser removidas do ambiente.
 */
@Slf4j
@Component
public class PlatformAdminBootstrap implements ApplicationRunner {

    private final PlatformAdminRepository admins;
    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;
    private final SlSmartProperties.BootstrapAdmin properties;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public PlatformAdminBootstrap(PlatformAdminRepository admins, AppUserRepository users,
                                  PasswordEncoder passwordEncoder, PasswordPolicy passwordPolicy,
                                  TransactionTemplate tx, ApplicationEventPublisher events,
                                  SlSmartProperties properties, Clock clock) {
        this.admins = admins;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.tx = tx;
        this.events = events;
        this.properties = properties.security().bootstrapAdmin();
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        TenantContext.runAsSystem(() -> tx.executeWithoutResult(status -> bootstrap()));
    }

    void bootstrap() {
        if (admins.count() > 0) {
            return;
        }
        if (!properties.configured()) {
            log.warn("Nenhum administrador da plataforma cadastrado. Defina SLSMART_BOOTSTRAP_ADMIN_EMAIL e "
                    + "SLSMART_BOOTSTRAP_ADMIN_PASSWORD para criá-lo na próxima inicialização.");
            return;
        }
        String email = Normalizers.email(properties.email());
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new IllegalStateException("SLSMART_BOOTSTRAP_ADMIN_EMAIL inválido.");
        }
        if (users.emailInUse(email, null)) {
            throw new IllegalStateException("SLSMART_BOOTSTRAP_ADMIN_EMAIL já pertence a um usuário de empresa.");
        }
        String problem = PasswordPolicy.check(properties.password(), email);
        if (problem != null) {
            throw new IllegalStateException("SLSMART_BOOTSTRAP_ADMIN_PASSWORD inválida: " + problem);
        }
        String name = Normalizers.text(properties.fullName());
        PlatformAdmin admin = admins.save(new PlatformAdmin(email, name == null ? "Administrador" : name,
                new LoginCredentials(passwordEncoder.encode(properties.password()), true, clock.instant())));
        events.publishEvent(AuditEvent.of(AuditActions.PLATFORM_ADMIN_BOOTSTRAPPED)
                .actor("SYSTEM", null, null)
                .entity("PLATFORM_ADMIN", admin.getId())
                .build());
        log.info("Administrador da plataforma criado ({}). A troca de senha será exigida no primeiro acesso.", email);
    }
}
