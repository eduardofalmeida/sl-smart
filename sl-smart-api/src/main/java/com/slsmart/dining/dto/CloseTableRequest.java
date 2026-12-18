package com.slsmart.dining.dto;

import com.slsmart.sales.dto.SalePaymentRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Fecha a mesa inteira com um pagamento só (D-125). Sem {@code tabIds}, entram todas as comandas
 * abertas da mesa. O pagamento é repartido entre as comandas, uma venda por comanda.
 */
public record CloseTableRequest(
        List<@NotNull UUID> tabIds,
        @NotEmpty List<@Valid SalePaymentRequest> payments,
        @Size(max = 255) String notes) {
}
