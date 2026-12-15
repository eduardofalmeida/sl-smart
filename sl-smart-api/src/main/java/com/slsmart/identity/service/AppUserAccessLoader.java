package com.slsmart.identity.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.repository.AppUserRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carrega o usuário com papéis e lojas já materializados. O filtro de acesso roda fora de transação
 * ({@code open-in-view: false}); sem isso, {@code roles} e {@code stores} disparam
 * {@code LazyInitializationException} ao calcular as lojas acessíveis.
 */
@Component
public class AppUserAccessLoader {

    private final AppUserRepository users;

    public AppUserAccessLoader(AppUserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public AppUser load(UUID id) {
        AppUser user = users.findById(id).orElse(null);
        if (user != null) {
            user.roleCodes();
            user.storeIds();
        }
        return user;
    }
}
