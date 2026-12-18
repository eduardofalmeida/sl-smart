package com.slsmart.customers.controller;

import com.slsmart.customers.dto.CustomerAddressRequest;
import com.slsmart.customers.dto.CustomerAddressResponse;
import com.slsmart.customers.dto.CustomerExportResponse;
import com.slsmart.customers.dto.CustomerPickerResponse;
import com.slsmart.customers.dto.CustomerRequest;
import com.slsmart.customers.dto.CustomerResponse;
import com.slsmart.customers.dto.LedgerAdjustRequest;
import com.slsmart.customers.dto.LoyaltyAdjustRequest;
import com.slsmart.customers.dto.QuickCustomerRequest;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
@Tag(name = "Clientes", description = "Cadastro, endereços, fidelidade e fiado")
public class CustomerController {

    private final CustomerService customers;
    private final CustomerLedgerService ledger;

    public CustomerController(CustomerService customers, CustomerLedgerService ledger) {
        this.customers = customers;
        this.ledger = ledger;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('CUSTOMERS_MANAGE','PDV_ACCESS','TAB_MANAGE','FINANCE_VIEW')")
    public PageResponse<?> list(@RequestParam(required = false) @Size(max = 120) String search,
                                @RequestParam(required = false) Boolean active,
                                @ParameterObject Pageable pageable) {
        if (fullFile()) {
            return customers.list(search, active, pageable);
        }
        return customers.listPicker(search, active, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('CUSTOMERS_MANAGE','PDV_ACCESS','TAB_MANAGE','FINANCE_VIEW')")
    public Object get(@PathVariable UUID id) {
        if (fullFile()) {
            return customers.get(id);
        }
        return customers.picker(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public ResponseEntity<CustomerResponse> create(@Valid @RequestBody CustomerRequest request) {
        CustomerResponse created = customers.create(request);
        return ResponseEntity.created(URI.create("/api/v1/customers/" + created.id())).body(created);
    }

    @PostMapping("/quick")
    @PreAuthorize("hasAnyAuthority('CUSTOMERS_MANAGE','PDV_ACCESS','TAB_MANAGE')")
    @Operation(summary = "Cadastro rápido (nome, telefone e CPF opcional) no balcão ou na comanda")
    public ResponseEntity<CustomerPickerResponse> quickCreate(@Valid @RequestBody QuickCustomerRequest request) {
        CustomerPickerResponse created = customers.quickCreate(request);
        return ResponseEntity.created(URI.create("/api/v1/customers/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public CustomerResponse update(@PathVariable UUID id, @Valid @RequestBody CustomerRequest request) {
        return customers.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    @Operation(summary = "Ativar cliente")
    public CustomerResponse activate(@PathVariable UUID id) {
        return customers.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    @Operation(summary = "Desativar cliente")
    public CustomerResponse deactivate(@PathVariable UUID id) {
        return customers.deactivate(id);
    }

    @GetMapping("/{id}/export")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    @Operation(summary = "Exportar dados pessoais (LGPD)")
    public CustomerExportResponse export(@PathVariable UUID id) {
        return customers.export(id);
    }

    @PostMapping("/{id}/anonymize")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    @Operation(summary = "Anonimizar cliente (LGPD)")
    public CustomerResponse anonymize(@PathVariable UUID id) {
        return customers.anonymize(id);
    }

    private static boolean fullFile() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "CUSTOMERS_MANAGE".equals(authority.getAuthority())
                        || "FINANCE_VIEW".equals(authority.getAuthority()));
    }

    @PostMapping("/{id}/addresses")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public ResponseEntity<CustomerAddressResponse> addAddress(@PathVariable UUID id,
                                                              @Valid @RequestBody CustomerAddressRequest request) {
        CustomerAddressResponse created = customers.addAddress(id, request);
        return ResponseEntity.created(URI.create("/api/v1/customers/" + id + "/addresses/" + created.id())).body(created);
    }

    @PutMapping("/{id}/addresses/{addressId}")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public CustomerAddressResponse updateAddress(@PathVariable UUID id, @PathVariable UUID addressId,
                                                 @Valid @RequestBody CustomerAddressRequest request) {
        return customers.updateAddress(id, addressId, request);
    }

    @DeleteMapping("/{id}/addresses/{addressId}")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public ResponseEntity<Void> deleteAddress(@PathVariable UUID id, @PathVariable UUID addressId) {
        customers.deleteAddress(id, addressId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/credit-adjust")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public CustomerResponse adjustCredit(@PathVariable UUID id, @Valid @RequestBody LedgerAdjustRequest request) {
        return ledger.adjustCredit(id, request);
    }

    @PostMapping("/{id}/loyalty-adjust")
    @PreAuthorize("hasAuthority('CUSTOMERS_MANAGE')")
    public CustomerResponse adjustLoyalty(@PathVariable UUID id, @Valid @RequestBody LoyaltyAdjustRequest request) {
        return ledger.adjustLoyalty(id, request);
    }
}
