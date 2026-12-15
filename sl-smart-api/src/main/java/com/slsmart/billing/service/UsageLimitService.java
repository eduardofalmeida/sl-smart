package com.slsmart.billing.service;

import com.slsmart.billing.domain.Subscription;
import com.slsmart.billing.repository.SubscriptionRepository;
import com.slsmart.identity.domain.UserStatus;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.tenant.repository.StoreRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UsageLimitService {

    private final SubscriptionRepository subscriptions;
    private final StoreRepository stores;
    private final AppUserRepository users;

    public UsageLimitService(SubscriptionRepository subscriptions, StoreRepository stores, AppUserRepository users) {
        this.subscriptions = subscriptions;
        this.stores = stores;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public void assertCanCreateStore(UUID tenantId) {
        Subscription subscription = requireUsable(tenantId);
        long current = stores.countByTenantIdAndActiveTrue(tenantId);
        if (current >= subscription.getPlan().getMaxStores()) {
            throw new BusinessRuleException("O plano " + subscription.getPlan().getName()
                    + " permite no máximo " + subscription.getPlan().getMaxStores() + " loja(s) ativa(s).");
        }
    }

    @Transactional(readOnly = true)
    public void assertCanCreateUser(UUID tenantId) {
        Subscription subscription = requireUsable(tenantId);
        long current = users.countByTenantIdAndStatus(tenantId, UserStatus.ACTIVE);
        if (current >= subscription.getPlan().getMaxUsers()) {
            throw new BusinessRuleException("O plano " + subscription.getPlan().getName()
                    + " permite no máximo " + subscription.getPlan().getMaxUsers() + " usuário(s) ativo(s).");
        }
    }

    private Subscription requireUsable(UUID tenantId) {
        Subscription subscription = subscriptions.findByTenantId(tenantId)
                .orElseThrow(() -> new BusinessRuleException("A empresa não possui assinatura ativa."));
        if (!subscription.usable()) {
            throw new BusinessRuleException("A assinatura da empresa não permite novas inclusões.");
        }
        return subscription;
    }
}
