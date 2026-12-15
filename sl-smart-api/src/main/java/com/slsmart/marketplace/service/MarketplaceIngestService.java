package com.slsmart.marketplace.service;

import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.service.DeliveryOrderService;
import com.slsmart.delivery.service.PublicStoreScope;
import com.slsmart.marketplace.domain.MarketplaceOrder;
import com.slsmart.marketplace.dto.MarketplaceIngestRequest;
import com.slsmart.marketplace.dto.MarketplaceIngestResponse;
import com.slsmart.marketplace.repository.MarketplaceOrderRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import com.slsmart.tenant.service.WebhookAuthenticator;
import com.slsmart.tenant.service.WebhookAuthenticator.Kind;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceIngestService {

    private final MarketplaceOrderRepository orders;
    private final DeliveryOrderService deliveries;
    private final PublicStoreScope storeScope;
    private final StoreRepository stores;
    private final WebhookAuthenticator authenticator;

    public MarketplaceIngestService(MarketplaceOrderRepository orders, DeliveryOrderService deliveries,
                                    PublicStoreScope storeScope, StoreRepository stores,
                                    WebhookAuthenticator authenticator) {
        this.orders = orders;
        this.deliveries = deliveries;
        this.storeScope = storeScope;
        this.stores = stores;
        this.authenticator = authenticator;
    }

    public MarketplaceIngestResponse ingestPublic(String secret, String slug, MarketplaceIngestRequest request) {
        return storeScope.run(slug, store -> {
            authenticator.require(store.getTenantId(), secret, Kind.MARKETPLACE);
            return ingest(store, request);
        });
    }

    @Transactional
    public MarketplaceIngestResponse ingestAuthenticated(MarketplaceIngestRequest request) {
        Store store = stores.findById(StoreContext.requireStoreId())
                .orElseThrow(() -> new ResourceNotFoundException("Loja"));
        return ingest(store, request);
    }

    private MarketplaceIngestResponse ingest(Store store, MarketplaceIngestRequest request) {
        String provider = Normalizers.text(request.provider());
        String externalId = Normalizers.text(request.externalOrderId());
        if (provider == null || externalId == null) {
            throw new BusinessRuleException("Informe provedor e ID externo do pedido.");
        }
        UUID tenantId = store.getTenantId();
        var existing = orders.findByTenantIdAndProviderAndExternalOrderId(tenantId, provider, externalId);
        if (existing.isPresent() && existing.get().getDeliveryOrderId() != null) {
            MarketplaceOrder row = existing.get();
            return new MarketplaceIngestResponse(row.getId(), row.getProvider(), row.getExternalOrderId(),
                    row.getDeliveryOrderId(), null, row.getStatus());
        }
        MarketplaceOrder row = existing.orElseGet(() -> orders.saveAndFlush(
                new MarketplaceOrder(tenantId, store.getId(), provider, externalId,
                        provider + " #" + externalId)));
        String key = ("mkt-" + provider + "-" + externalId).replaceAll("[^a-zA-Z0-9_-]", "");
        if (key.length() > 64) {
            key = key.substring(0, 64);
        }
        if (key.length() < 8) {
            key = (key + "xxxxxxxx").substring(0, 8);
        }
        try {
            DeliveryResponses.Order created = deliveries.checkout(store, request.order(), key);
            row.linkDelivery(created.id());
            orders.saveAndFlush(row);
            return new MarketplaceIngestResponse(row.getId(), provider, externalId, created.id(),
                    created.trackingCode(), row.getStatus());
        } catch (RuntimeException ex) {
            row.markFailed(truncate(ex.getMessage()));
            orders.saveAndFlush(row);
            throw ex;
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > 500 ? value.substring(0, 500) : value;
    }
}
