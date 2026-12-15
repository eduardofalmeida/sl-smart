package com.slsmart.system.controller;

import com.slsmart.system.dto.SystemStatusResponse;
import com.slsmart.system.service.SystemStatusService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/system")
@Tag(name = "Sistema", description = "Disponibilidade e versão da API")
public class SystemStatusController {

    private final SystemStatusService systemStatusService;

    public SystemStatusController(SystemStatusService systemStatusService) {
        this.systemStatusService = systemStatusService;
    }

    @GetMapping("/status")
    @SecurityRequirements
    @Operation(summary = "Consultar status da API",
            description = "Endpoint público usado pelo frontend para verificar conectividade e versão do servidor.")
    @ApiResponse(responseCode = "200", description = "API disponível")
    public SystemStatusResponse status() {
        return systemStatusService.currentStatus();
    }
}
