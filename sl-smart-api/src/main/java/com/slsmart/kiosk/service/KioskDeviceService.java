package com.slsmart.kiosk.service;

import com.slsmart.kiosk.domain.KioskDevice;
import com.slsmart.kiosk.dto.KioskDtos;
import com.slsmart.kiosk.repository.KioskDeviceRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Totens da loja (D-129). O link carrega um token aleatório de 256 bits mostrado uma única vez; o banco guarda
 * só o SHA-256. Revogar é definitivo: para trocar o link, cria-se outro dispositivo.
 */
@Service
public class KioskDeviceService {

    static final int MAX_ACTIVE_PER_STORE = 20;
    private static final String ENTITY = "KIOSK_DEVICE";
    private static final int TOKEN_BYTES = 32;

    private final KioskDeviceRepository devices;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public KioskDeviceService(KioskDeviceRepository devices, CrossTenantGuard crossTenantGuard,
                              ApplicationEventPublisher events, Clock clock) {
        this.devices = devices;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<KioskDtos.Device> list() {
        return devices.findByStoreIdOrderByCreatedAtDesc(StoreContext.requireStoreId()).stream()
                .map(device -> KioskDtos.Device.of(device, null)).toList();
    }

    @Transactional
    public KioskDtos.Device create(KioskDtos.DeviceRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        String name = Normalizers.text(request.name());
        if (name == null) {
            throw new BusinessRuleException("Informe o nome do totem.");
        }
        if (devices.countByStoreIdAndRevokedAtIsNull(storeId) >= MAX_ACTIVE_PER_STORE) {
            throw new BusinessRuleException("Limite de " + MAX_ACTIVE_PER_STORE
                    + " totens ativos por loja. Revogue um que não esteja em uso.");
        }
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        KioskDevice saved = devices.saveAndFlush(new KioskDevice(TenantContext.requireTenantId(), storeId, name,
                hash(token), CurrentPrincipal.require().subjectId()));
        events.publishEvent(AuditEvent.of(AuditActions.KIOSK_DEVICE_CREATED).entity(ENTITY, saved.getId())
                .change(null, KioskDtos.Device.of(saved, null)).build());
        return KioskDtos.Device.of(saved, token);
    }

    @Transactional
    public KioskDtos.Device revoke(UUID id) {
        KioskDevice device = devices.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, "Totem"));
        if (!device.isActive()) {
            return KioskDtos.Device.of(device, null);
        }
        KioskDtos.Device before = KioskDtos.Device.of(device, null);
        device.revoke(CurrentPrincipal.require().subjectId(), clock.instant());
        KioskDtos.Device after = KioskDtos.Device.of(devices.saveAndFlush(device), null);
        events.publishEvent(AuditEvent.of(AuditActions.KIOSK_DEVICE_REVOKED).entity(ENTITY, id)
                .change(before, after).build());
        return after;
    }

    static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponível.", ex);
        }
    }
}
