package com.slsmart.kiosk.service;

import com.slsmart.catalog.service.StorePricingService;
import com.slsmart.dining.dto.PublicTableOrderRequest;
import com.slsmart.dining.dto.TabResponse;
import com.slsmart.dining.service.TabService;
import com.slsmart.kiosk.domain.KioskDevice;
import com.slsmart.kiosk.dto.KioskDtos;
import com.slsmart.kiosk.repository.KioskDeviceRepository;
import com.slsmart.sales.service.IdempotencyService;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.repository.StoreRepository;
import java.time.Clock;
import java.util.function.BiFunction;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * Lado público do totem (D-129). O token só dá acesso ao cardápio da loja e a criar pedido; nada de consulta
 * de comandas, clientes ou vendas. Token desconhecido ou revogado responde como inexistente.
 */
@Service
public class PublicKioskService {

    private final KioskDeviceRepository devices;
    private final StoreRepository stores;
    private final StorePricingService pricing;
    private final TabService tabs;
    private final IdempotencyService idempotency;
    private final Clock clock;

    public PublicKioskService(KioskDeviceRepository devices, StoreRepository stores, StorePricingService pricing,
                              TabService tabs, IdempotencyService idempotency, Clock clock) {
        this.devices = devices;
        this.stores = stores;
        this.pricing = pricing;
        this.tabs = tabs;
        this.idempotency = idempotency;
        this.clock = clock;
    }

    public KioskDtos.Menu menu(String token) {
        return inDevice(token, (device, store) -> new KioskDtos.Menu(store.getName(), device.getName(),
                pricing.items(null, null, clock.instant(), PageRequest.of(0, Pageables.MAX_PAGE_SIZE)).content()));
    }

    public KioskDtos.OrderPlaced order(String token, PublicTableOrderRequest request, String idempotencyKey) {
        return inDevice(token, (device, store) -> {
            TabResponse tab = idempotency.run(idempotencyKey, request, TabResponse.class, "POST",
                    "/api/v1/public/kiosk/" + device.getId() + "/orders",
                    () -> tabs.placeKioskOrder(device.getName(), request));
            devices.findById(device.getId()).ifPresent(found -> {
                found.markUsed(clock.instant());
                devices.save(found);
            });
            return new KioskDtos.OrderPlaced(tab.number(), tab.guestName(), tab.total(), tab.items().size());
        });
    }

    private <T> T inDevice(String token, BiFunction<KioskDevice, Store, T> action) {
        if (token == null || token.length() < 20 || token.length() > 100) {
            throw new ResourceNotFoundException("Totem");
        }
        KioskDevice device = TenantContext.callAsSystem(() -> devices.findByTokenHash(KioskDeviceService.hash(token))
                .filter(KioskDevice::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Totem")));
        Store store = TenantContext.callAsSystem(() -> stores.findById(device.getStoreId())
                .filter(Store::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Loja")));
        StoreContext.set(store.getId());
        try {
            return TenantContext.callInTenant(store.getTenantId(), () -> action.apply(device, store));
        } finally {
            StoreContext.clear();
        }
    }
}
