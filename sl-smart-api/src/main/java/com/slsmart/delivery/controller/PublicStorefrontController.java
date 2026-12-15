package com.slsmart.delivery.controller;

import com.slsmart.catalog.dto.CategoryResponse;
import com.slsmart.catalog.dto.StoreItem;
import com.slsmart.delivery.dto.DeliveryResponses;
import com.slsmart.delivery.dto.PublicCheckoutRequest;
import com.slsmart.delivery.dto.PublicQuoteRequest;
import com.slsmart.delivery.service.DeliveryOrderService;
import com.slsmart.delivery.service.PublicStoreScope;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/stores/{slug}")
@Tag(name = "Cardápio público", description = "Consulta e checkout sem autenticação, por slug da loja")
public class PublicStorefrontController {

    private final PublicStoreScope scope;
    private final DeliveryOrderService orders;

    public PublicStorefrontController(PublicStoreScope scope, DeliveryOrderService orders) {
        this.scope = scope;
        this.orders = orders;
    }

    @GetMapping
    @Operation(summary = "Dados públicos da loja")
    public DeliveryResponses.PublicStore store(@PathVariable String slug) {
        return scope.run(slug, orders::storefront);
    }

    @GetMapping("/menu")
    @Operation(summary = "Itens vendáveis da loja")
    public PageResponse<StoreItem> menu(@PathVariable String slug,
                                        @RequestParam(required = false) @Size(max = 120) String search,
                                        @RequestParam(required = false) UUID categoryId) {
        return scope.run(slug, store -> orders.menu(search, categoryId));
    }

    @GetMapping("/categories")
    @Operation(summary = "Categorias ativas")
    public List<CategoryResponse> categories(@PathVariable String slug) {
        return scope.run(slug, store -> orders.publicCategories());
    }

    @GetMapping("/items/{variantId}")
    @Operation(summary = "Item com adicionais")
    public DeliveryResponses.PublicItem item(@PathVariable String slug, @PathVariable UUID variantId) {
        return scope.run(slug, store -> orders.item(variantId));
    }

    @PostMapping("/quote")
    @Operation(summary = "Calcular taxas e totais")
    public DeliveryResponses.Quote quote(@PathVariable String slug, @Valid @RequestBody PublicQuoteRequest request) {
        return scope.run(slug, store -> orders.quote(store, request.fulfillment(), request.zipCode(),
                request.couponCode(), request.items()));
    }

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Finalizar pedido", description = "Header Idempotency-Key obrigatório.")
    public DeliveryResponses.Order checkout(@PathVariable String slug,
                                            @RequestHeader(value = "Idempotency-Key", required = false) String key,
                                            @Valid @RequestBody PublicCheckoutRequest request) {
        return scope.run(slug, store -> orders.checkout(store, request, key));
    }

    @GetMapping("/orders")
    @Operation(summary = "Listar pedidos pelo telefone do cliente")
    public List<DeliveryResponses.OrderSummary> byPhone(@PathVariable String slug,
                                                        @RequestParam @Size(min = 10, max = 32) String phone) {
        return scope.run(slug, store -> orders.trackByPhone(phone));
    }

    @GetMapping("/loyalty")
    @Operation(summary = "Saldo de pontos pelo telefone (somente leitura)")
    public DeliveryResponses.LoyaltyBalance loyalty(@PathVariable String slug,
                                                    @RequestParam @Size(min = 10, max = 32) String phone) {
        return scope.run(slug, store -> orders.loyaltyByPhone(phone));
    }

    @GetMapping("/orders/{code}")
    @Operation(summary = "Acompanhar pedido pelo código e pelo telefone")
    public DeliveryResponses.PublicTracking track(@PathVariable String slug, @PathVariable String code,
                                                  @RequestParam @Size(min = 8, max = 32) String phone) {
        return scope.run(slug, store -> orders.track(code, phone));
    }
}
