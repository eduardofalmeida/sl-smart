package com.slsmart.kiosk.controller;

import com.slsmart.kiosk.dto.KioskDtos;
import com.slsmart.kiosk.service.KioskDeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/kiosk/devices")
@Tag(name = "Totem", description = "Links de dispositivo do totem (D-129)")
@PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
public class KioskDeviceController {

    private final KioskDeviceService devices;

    public KioskDeviceController(KioskDeviceService devices) {
        this.devices = devices;
    }

    @GetMapping
    @Operation(summary = "Totens da loja")
    public List<KioskDtos.Device> list() {
        return devices.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Gerar link de totem", description = "O token volta só nesta resposta.")
    public KioskDtos.Device create(@Valid @RequestBody KioskDtos.DeviceRequest request) {
        return devices.create(request);
    }

    @PostMapping("/{id}/revoke")
    @Operation(summary = "Revogar totem", description = "Definitivo: o link deixa de funcionar na hora.")
    public KioskDtos.Device revoke(@PathVariable UUID id) {
        return devices.revoke(id);
    }
}
