package com.slsmart.delivery.controller;

import com.slsmart.delivery.domain.DeliveryStatus;
import com.slsmart.delivery.dto.DeliveryActionRequest;
import com.slsmart.delivery.dto.DeliveryStepBackRequest;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.service.DeliveryOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/delivery/orders")
@Tag(name = "Delivery", description = "Kanban, aceite, despacho e entrega")
@PreAuthorize("hasAuthority('DELIVERY_MANAGE')")
public class DeliveryOrderController {

    private final DeliveryOrderService orders;

    public DeliveryOrderController(DeliveryOrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    @Operation(summary = "Listar pedidos da loja")
    public List<DeliveryResponses.Order> list(@RequestParam(required = false) DeliveryStatus status) {
        return orders.list(status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar pedido")
    public DeliveryResponses.Order get(@PathVariable UUID id) {
        return orders.get(id);
    }

    @PostMapping("/{id}/accept")
    @Operation(summary = "Aceitar pedido e gerar tickets de cozinha")
    public DeliveryResponses.Order accept(@PathVariable UUID id) {
        return orders.accept(id);
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Recusar pedido e liberar reserva")
    public DeliveryResponses.Order reject(@PathVariable UUID id, @Valid @RequestBody(required = false)
                                          DeliveryActionRequest request) {
        return orders.reject(id, request == null ? new DeliveryActionRequest(null, null, null) : request);
    }

    @PostMapping("/{id}/preparing")
    @Operation(summary = "Marcar em preparo")
    public DeliveryResponses.Order preparing(@PathVariable UUID id) {
        return orders.advance(id, com.slsmart.delivery.domain.DeliveryStatus.PREPARING);
    }

    @PostMapping("/{id}/ready")
    @Operation(summary = "Marcar pronto")
    public DeliveryResponses.Order ready(@PathVariable UUID id) {
        return orders.advance(id, com.slsmart.delivery.domain.DeliveryStatus.READY);
    }

    @PostMapping("/{id}/dispatch")
    @Operation(summary = "Despachar com entregador")
    public DeliveryResponses.Order dispatch(@PathVariable UUID id, @Valid @RequestBody DeliveryActionRequest request) {
        return orders.dispatch(id, request);
    }

    @PostMapping("/{id}/deliver")
    @Operation(summary = "Confirmar entrega e faturar")
    public DeliveryResponses.Order deliver(@PathVariable UUID id, @Valid @RequestBody(required = false)
                                           DeliveryActionRequest request) {
        return orders.deliver(id, request);
    }

    @PostMapping("/{id}/step-back")
    @Operation(summary = "Voltar uma etapa com motivo (preparo, pronto ou despacho)")
    public DeliveryResponses.Order stepBack(@PathVariable UUID id, @Valid @RequestBody DeliveryStepBackRequest request) {
        return orders.stepBack(id, request);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancelar pedido aberto")
    public DeliveryResponses.Order cancel(@PathVariable UUID id, @Valid @RequestBody(required = false)
                                          DeliveryActionRequest request) {
        return orders.cancel(id, request == null ? new DeliveryActionRequest(null, null, null) : request);
    }
}
