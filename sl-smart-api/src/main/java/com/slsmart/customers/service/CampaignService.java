package com.slsmart.customers.service;

import com.slsmart.customers.domain.Campaign;
import com.slsmart.customers.domain.CampaignSend;
import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.dto.CampaignRequest;
import com.slsmart.customers.dto.CampaignResponse;
import com.slsmart.customers.repository.CampaignRepository;
import com.slsmart.customers.repository.CampaignSendRepository;
import com.slsmart.customers.repository.CustomerRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.whatsapp.domain.WhatsAppTemplates;
import com.slsmart.whatsapp.service.NotificationDispatchService;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CampaignService {

    static final String ENTITY = "CAMPAIGN";
    private static final Map<String, String> SORTS = Map.of("createdAt", "createdAt", "title", "title");

    private final CampaignRepository campaigns;
    private final CampaignSendRepository sends;
    private final CustomerRepository customers;
    private final StoreRepository stores;
    private final NotificationDispatchService notifications;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CampaignService(CampaignRepository campaigns, CampaignSendRepository sends, CustomerRepository customers,
                           StoreRepository stores, NotificationDispatchService notifications,
                           CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events, Clock clock) {
        this.campaigns = campaigns;
        this.sends = sends;
        this.customers = customers;
        this.stores = stores;
        this.notifications = notifications;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<CampaignResponse> list(Pageable pageable) {
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.of(campaigns.findByTenantId(TenantContext.requireTenantId(), page), this::toResponse);
    }

    @Transactional
    public CampaignResponse create(CampaignRequest request) {
        Campaign campaign = campaigns.saveAndFlush(new Campaign(TenantContext.requireTenantId(),
                request.title().trim(), request.body().trim()));
        CampaignResponse response = toResponse(campaign);
        events.publishEvent(AuditEvent.of(AuditActions.CAMPAIGN_CREATED).entity(ENTITY, campaign.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public CampaignResponse send(UUID id) {
        Campaign campaign = campaigns.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, "Campanha"));
        List<Customer> recipients = customers.findByTenantIdAndMarketingConsentTrueAndActiveTrue(
                TenantContext.requireTenantId());
        if (recipients.isEmpty()) {
            throw new BusinessRuleException("Nenhum cliente com consentimento de marketing (RN-LGPD-01).");
        }
        String storeName = stores.findById(StoreContext.requireStoreId()).map(store -> store.getName()).orElse("");
        List<CampaignSend> rows = new ArrayList<>();
        for (Customer customer : recipients) {
            CampaignSend send = new CampaignSend(campaign.getTenantId(), campaign.getId(), customer.getId());
            String phone = customer.getPhone();
            if (phone == null || phone.isBlank()) {
                send.markSkipped("Cliente sem telefone");
            } else {
                try {
                    UUID logId = notifications.enqueueRendered(WhatsAppTemplates.CAMPAIGN, phone, Map.of(
                            "store", storeName,
                            "title", campaign.getTitle(),
                            "body", campaign.getBody(),
                            "customer", customer.getName() == null ? "" : customer.getName()));
                    send.markSent(logId);
                } catch (RuntimeException ex) {
                    send.markFailed(ex.getMessage());
                }
            }
            rows.add(send);
        }
        campaign.markSent(recipients.size(), clock.instant());
        sends.saveAll(rows);
        CampaignResponse response = toResponse(campaigns.saveAndFlush(campaign));
        events.publishEvent(AuditEvent.of(AuditActions.CAMPAIGN_SENT).entity(ENTITY, id)
                .change(null, response).build());
        return response;
    }

    private CampaignResponse toResponse(Campaign campaign) {
        return new CampaignResponse(campaign.getId(), campaign.getTitle(), campaign.getBody(), campaign.getStatus(),
                campaign.getSentAt(), campaign.getRecipientCount(), campaign.getCreatedAt(), campaign.getUpdatedAt(),
                campaign.getVersion());
    }
}
