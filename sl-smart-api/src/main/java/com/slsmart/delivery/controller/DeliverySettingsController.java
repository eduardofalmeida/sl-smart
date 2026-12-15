package com.slsmart.delivery.controller;

import com.slsmart.delivery.dto.AcceptingOrdersRequest;
import com.slsmart.delivery.dto.CouponRequest;
import com.slsmart.delivery.dto.CourierRequest;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.dto.DeliverySettingsRequest;
import com.slsmart.delivery.dto.DeliveryZoneRequest;
import com.slsmart.delivery.dto.StoreHoursUpdateRequest;
import com.slsmart.delivery.service.DeliverySettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/delivery")
@Tag(name = "Delivery — configuração", description = "Horários, zonas, entregadores e cupons")
public class DeliverySettingsController {

    private final DeliverySettingsService settings;

    public DeliverySettingsController(DeliverySettingsService settings) {
        this.settings = settings;
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Configurações operacionais da loja")
    public DeliveryResponses.Settings getSettings() {
        return settings.getSettings();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Atualizar configurações")
    public DeliveryResponses.Settings updateSettings(@Valid @RequestBody DeliverySettingsRequest request) {
        return settings.updateSettings(request);
    }

    @PutMapping("/accepting-orders")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Abrir ou fechar o cardápio público (além do horário)")
    public DeliveryResponses.Settings setAcceptingOrders(@Valid @RequestBody AcceptingOrdersRequest request) {
        return settings.setAcceptingOrders(request);
    }

    @GetMapping("/hours")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Horário de funcionamento")
    public List<DeliveryResponses.Hours> hours() {
        return settings.listHours();
    }

    @PutMapping("/hours")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Atualizar horário")
    public List<DeliveryResponses.Hours> updateHours(@Valid @RequestBody StoreHoursUpdateRequest request) {
        return settings.updateHours(request);
    }

    @GetMapping("/zones")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    public List<DeliveryResponses.Zone> zones() {
        return settings.listZones();
    }

    @PostMapping("/zones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    public DeliveryResponses.Zone createZone(@Valid @RequestBody DeliveryZoneRequest request) {
        return settings.createZone(request);
    }

    @PutMapping("/zones/{id}")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    public DeliveryResponses.Zone updateZone(@PathVariable UUID id, @Valid @RequestBody DeliveryZoneRequest request) {
        return settings.updateZone(id, request);
    }

    @DeleteMapping("/zones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Excluir zona sem pedidos")
    public void deleteZone(@PathVariable UUID id) {
        settings.deleteZone(id);
    }

    @GetMapping("/couriers")
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    public List<DeliveryResponses.CourierRow> couriers() {
        return settings.listCouriers();
    }

    @PostMapping("/couriers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    public DeliveryResponses.CourierRow createCourier(@Valid @RequestBody CourierRequest request) {
        return settings.createCourier(request);
    }

    @PutMapping("/couriers/{id}")
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    public DeliveryResponses.CourierRow updateCourier(@PathVariable UUID id,
                                                      @Valid @RequestBody CourierRequest request) {
        return settings.updateCourier(id, request);
    }

    @DeleteMapping("/couriers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
    @Operation(summary = "Excluir entregador sem pedidos")
    public void deleteCourier(@PathVariable UUID id) {
        settings.deleteCourier(id);
    }

    @GetMapping("/coupons")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    public List<DeliveryResponses.CouponRow> coupons() {
        return settings.listCoupons();
    }

    @PostMapping("/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    public DeliveryResponses.CouponRow createCoupon(@Valid @RequestBody CouponRequest request) {
        return settings.createCoupon(request);
    }

    @PutMapping("/coupons/{id}")
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    public DeliveryResponses.CouponRow updateCoupon(@PathVariable UUID id, @Valid @RequestBody CouponRequest request) {
        return settings.updateCoupon(id, request);
    }

    @DeleteMapping("/coupons/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyAuthority('DELIVERY_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Excluir cupom sem pedidos")
    public void deleteCoupon(@PathVariable UUID id) {
        settings.deleteCoupon(id);
    }
}
