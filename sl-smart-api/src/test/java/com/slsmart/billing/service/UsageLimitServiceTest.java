package com.slsmart.billing.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.slsmart.billing.domain.Plan;
import com.slsmart.billing.domain.Subscription;
import com.slsmart.billing.repository.SubscriptionRepository;
import com.slsmart.identity.domain.UserStatus;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.tenant.repository.StoreRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UsageLimitServiceTest {

    @Mock private SubscriptionRepository subscriptions;
    @Mock private StoreRepository stores;
    @Mock private AppUserRepository users;
    private UsageLimitService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new UsageLimitService(subscriptions, stores, users);
    }

    @Test
    void enforcesStoreAndUserCaps() {
        Plan basic = new Plan("BASIC", "Basic", null, new BigDecimal("99.00"), new BigDecimal("990.00"),
                1, 5, false, false, false, false);
        Subscription subscription = new Subscription(tenantId, basic, Instant.parse("2026-10-30T15:00:00Z"));
        when(subscriptions.findByTenantId(tenantId)).thenReturn(Optional.of(subscription));
        when(stores.countByTenantIdAndActiveTrue(tenantId)).thenReturn(0L);
        assertThatCode(() -> service.assertCanCreateStore(tenantId)).doesNotThrowAnyException();
        when(stores.countByTenantIdAndActiveTrue(tenantId)).thenReturn(1L);
        assertThatThrownBy(() -> service.assertCanCreateStore(tenantId)).isInstanceOf(BusinessRuleException.class);

        when(users.countByTenantIdAndStatus(tenantId, UserStatus.ACTIVE)).thenReturn(4L);
        assertThatCode(() -> service.assertCanCreateUser(tenantId)).doesNotThrowAnyException();
        when(users.countByTenantIdAndStatus(tenantId, UserStatus.ACTIVE)).thenReturn(5L);
        assertThatThrownBy(() -> service.assertCanCreateUser(tenantId)).isInstanceOf(BusinessRuleException.class);

        subscription.markPastDue();
        assertThatThrownBy(() -> service.assertCanCreateStore(tenantId)).isInstanceOf(BusinessRuleException.class);

        when(subscriptions.findByTenantId(tenantId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.assertCanCreateUser(tenantId)).isInstanceOf(BusinessRuleException.class);
    }
}
