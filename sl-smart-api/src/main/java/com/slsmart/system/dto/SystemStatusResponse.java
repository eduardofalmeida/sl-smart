package com.slsmart.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Informações públicas de disponibilidade da API")
public record SystemStatusResponse(
        @Schema(description = "Nome da aplicação", example = "SL Smart API") String application,
        @Schema(description = "Versão implantada", example = "0.1.0-SNAPSHOT") String version,
        @Schema(description = "Horário atual do servidor em UTC", example = "2026-10-30T19:10:00Z") Instant serverTime) {
}
