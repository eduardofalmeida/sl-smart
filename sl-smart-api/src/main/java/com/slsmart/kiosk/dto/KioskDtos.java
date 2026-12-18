package com.slsmart.kiosk.dto;

import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.kiosk.domain.KioskDevice;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Totem por link de dispositivo (D-129). */
public final class KioskDtos {

    private KioskDtos() {
    }

    public record DeviceRequest(@NotBlank @Size(max = 80) String name) {
    }

    /** {@code token} só aparece na criação: depois disso, nem o servidor sabe qual é. */
    public record Device(UUID id, String name, boolean active, Instant lastUsedAt, Instant createdAt,
                         Instant revokedAt, String token) {
        public static Device of(KioskDevice row, String token) {
            return new Device(row.getId(), row.getName(), row.isActive(), row.getLastUsedAt(), row.getCreatedAt(),
                    row.getRevokedAt(), token);
        }
    }

    /** Cardápio público do totem: só o necessário para pedir. */
    public record Menu(String storeName, String deviceName, List<StoreItem> items) {
    }

    /** Resposta do pedido para a tela do totem; sem ids internos. */
    public record OrderPlaced(String number, String guestName, BigDecimal total, int items) {
    }
}
