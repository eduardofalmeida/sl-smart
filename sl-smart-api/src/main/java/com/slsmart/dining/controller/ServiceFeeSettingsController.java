package com.slsmart.dining.controller;

import com.slsmart.dining.dto.ServiceFeeSettingsRequest;
import com.slsmart.dining.dto.ServiceFeeSettingsResponse;
import com.slsmart.dining.service.ServiceFeeSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dining/service-fee")
@Tag(name = "Comandas")
public class ServiceFeeSettingsController {

    private final ServiceFeeSettingsService service;

    public ServiceFeeSettingsController(ServiceFeeSettingsService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('TAB_MANAGE', 'SETTINGS_MANAGE')")
    @Operation(summary = "Taxa de serviço da loja ativa")
    public ServiceFeeSettingsResponse get() {
        return service.get();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('SETTINGS_MANAGE')")
    @Operation(summary = "Liga, desliga ou altera o percentual da taxa de serviço (vale para comandas novas)")
    public ServiceFeeSettingsResponse update(@Valid @RequestBody ServiceFeeSettingsRequest request) {
        return service.update(request);
    }
}
