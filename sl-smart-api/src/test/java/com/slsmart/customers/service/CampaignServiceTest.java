package com.slsmart.customers.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.customers.domain.Campaign;
import com.slsmart.customers.domain.CampaignStatus;
import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.dto.CampaignRequest;
import com.slsmart.customers.repository.CampaignRepository;
import com.slsmart.customers.repository.CampaignSendRepository;
import com.slsmart.customers.repository.CustomerRepository;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.whatsapp.service.NotificationDispatchService;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock
    private CampaignRepository campaigns;
    @Mock
    private CampaignSendRepository sends;
    @Mock
    private CustomerRepository customers;
    @Mock
    private StoreRepository stores;
    @Mock
    private NotificationDispatchService notifications;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private CampaignService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CampaignService(campaigns, sends, customers, stores, notifications, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void createListSendAndRefuseWithoutConsent() {
        when(campaigns.saveAndFlush(any(Campaign.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var created = service.create(new CampaignRequest("Happy Hour", "Venha hoje"));
        assertThat(created.status()).isEqualTo(CampaignStatus.DRAFT);
        when(campaigns.findByTenantId(any(), any())).thenReturn(new PageImpl<>(List.of(
                new Campaign(tenantId, "Happy Hour", "Venha hoje"))));
        assertThat(service.list(PageRequest.of(0, 20)).content()).hasSize(1);

        Campaign campaign = new Campaign(tenantId, "Happy Hour", "Venha hoje");
        when(campaigns.findByIdAndTenantId(campaign.getId(), tenantId)).thenReturn(Optional.of(campaign));
        when(customers.findByTenantIdAndMarketingConsentTrueAndActiveTrue(tenantId)).thenReturn(List.of());
        assertThatThrownBy(() -> service.send(campaign.getId())).isInstanceOf(BusinessRuleException.class);

        Customer customer = new Customer(tenantId, "Maria", null, null, null, null, BigDecimalZero(), true,
                Instant.parse("2026-10-30T15:00:00Z"));
        when(customers.findByTenantIdAndMarketingConsentTrueAndActiveTrue(tenantId)).thenReturn(List.of(customer));
        when(sends.saveAll(any())).thenReturn(List.of());
        assertThat(service.send(campaign.getId()).status()).isEqualTo(CampaignStatus.SENT);
        assertThatThrownBy(() -> service.send(campaign.getId())).isInstanceOf(BusinessRuleException.class);
    }

    private static java.math.BigDecimal BigDecimalZero() {
        return java.math.BigDecimal.ZERO;
    }
}
