package com.slsmart.customers.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.domain.CustomerAddress;
import com.slsmart.customers.domain.LoyaltyAccount;
import com.slsmart.customers.dto.CustomerAddressRequest;
import com.slsmart.customers.dto.CustomerPickerResponse;
import com.slsmart.customers.dto.CustomerRequest;
import com.slsmart.customers.dto.QuickCustomerRequest;
import com.slsmart.customers.repository.CustomerAddressRepository;
import com.slsmart.customers.repository.CustomerCreditRepository;
import com.slsmart.customers.repository.CustomerRepository;
import com.slsmart.customers.repository.LoyaltyAccountRepository;
import com.slsmart.sales.service.SalesCustomerQuery;
import com.slsmart.shared.domain.Address;
import com.slsmart.shared.dto.AddressDto;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customers;
    @Mock
    private CustomerAddressRepository addresses;
    @Mock
    private LoyaltyAccountRepository loyalty;
    @Mock
    private CustomerCreditRepository credits;
    @Mock
    private SalesCustomerQuery sales;
    @Mock
    private AddressMapper addressMapper;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private CustomerService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CustomerService(customers, addresses, loyalty, credits, sales, addressMapper, crossTenantGuard,
                events, Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void createUpdateListToggleAndAddress() {
        when(customers.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(loyalty.save(any(LoyaltyAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(credits.balanceOf(any())).thenReturn(BigDecimal.ZERO);
        when(loyalty.findByCustomerId(any())).thenReturn(Optional.of(new LoyaltyAccount(tenantId, UUID.randomUUID())));
        when(sales.stats(any())).thenReturn(new SalesCustomerQuery.PurchaseStats(1L, new BigDecimal("20.00"),
                Instant.parse("2026-10-30T15:00:00Z")));
        when(addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(any())).thenReturn(List.of());

        var created = service.create(new CustomerRequest("Maria", "39053344705", "a@b.com", "11999999999", "obs",
                new BigDecimal("100.00"), true, null));
        assertThat(created.name()).isEqualTo("Maria");
        assertThat(created.active()).isTrue();
        assertThat(created.marketingConsent()).isTrue();

        Customer stored = last(created.id());
        ReflectionTestUtils.setField(stored, "version", 1L);
        when(customers.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        when(customers.search(any(), any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(stored)));

        assertThat(service.update(stored.getId(), new CustomerRequest("Maria Silva", null, null, null, null,
                new BigDecimal("200.00"), false, 1L)).name()).isEqualTo("Maria Silva");
        assertThat(service.list(null, true, PageRequest.of(0, 20)).content()).hasSize(1);
        verify(customers).search(eq(tenantId), eq(""), eq(""), eq(true), any());
        assertThat(service.deactivate(stored.getId()).active()).isFalse();
        assertThatThrownBy(() -> service.requireActive(stored.getId())).isInstanceOf(BusinessRuleException.class);
        assertThat(service.activate(stored.getId()).active()).isTrue();
        assertThat(service.get(stored.getId()).id()).isEqualTo(stored.getId());

        Address address = new Address("Rua A", "10", null, "Centro", "São Paulo", "SP", "01001000");
        when(addressMapper.toEntity(any())).thenReturn(address);
        when(addressMapper.toDto(address)).thenReturn(new AddressDto("Rua A", "10", null, "Centro", "São Paulo", "SP",
                "01001000"));
        when(addresses.saveAndFlush(any(CustomerAddress.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var added = service.addAddress(stored.getId(), new CustomerAddressRequest("Casa", true,
                new AddressDto("Rua A", "10", null, "Centro", "São Paulo", "SP", "01001000")));
        assertThat(added.label()).isEqualTo("Casa");
    }

    @Test
    void duplicateDocumentAndMissing() {
        when(customers.existsByTenantIdAndDocument(tenantId, "39053344705")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new CustomerRequest("Maria", "39053344705", null, null, null, null,
                false, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.DUPLICATE_VALUE);

        UUID id = UUID.randomUUID();
        when(customers.findByIdAndTenantId(id, tenantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("CUSTOMER", id, "Cliente")).thenReturn(new ResourceNotFoundException("Cliente"));
        assertThatThrownBy(() -> service.get(id)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> CustomerService.document("123")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void captureFromDeliveryCriaClienteComEndereco() {
        when(customers.findByTenantIdAndDocument(tenantId, "39053344705")).thenReturn(Optional.empty());
        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of());
        when(customers.existsByTenantIdAndDocument(tenantId, "39053344705")).thenReturn(false);
        when(customers.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", UUID.randomUUID());
            return customer;
        });
        when(loyalty.save(any(LoyaltyAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(any())).thenReturn(List.of());
        when(addresses.saveAndFlush(any(CustomerAddress.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Address address = new Address("Rua A", "10", null, "Centro", "São Paulo", "SP", "01001000");
        UUID id = service.captureFromDelivery("Maria", "11999999999", "39053344705", address);

        assertThat(id).isNotNull();
        var addressCaptor = org.mockito.ArgumentCaptor.forClass(CustomerAddress.class);
        org.mockito.Mockito.verify(addresses).saveAndFlush(addressCaptor.capture());
        assertThat(addressCaptor.getValue().getLabel()).isEqualTo("Delivery");
        assertThat(addressCaptor.getValue().isDefaultAddress()).isTrue();
    }

    @Test
    void captureFromDeliveryAtualizaClienteExistentePeloTelefone() {
        Customer stored = new Customer(tenantId, "Maria", null, null, "11999999999", null, BigDecimal.ZERO, false,
                Instant.parse("2026-10-30T15:00:00Z"));
        ReflectionTestUtils.setField(stored, "id", UUID.randomUUID());
        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of(stored));
        when(customers.existsByTenantIdAndDocumentAndIdNot(tenantId, "39053344705", stored.getId())).thenReturn(false);
        when(customers.saveAndFlush(stored)).thenReturn(stored);

        UUID id = service.captureFromDelivery("Maria Silva", "11999999999", "390.533.447-05", null);

        assertThat(id).isEqualTo(stored.getId());
        assertThat(stored.getName()).isEqualTo("Maria Silva");
        assertThat(stored.getDocument()).isEqualTo("39053344705");
    }

    @Test
    void captureFromDeliveryNaoCadastraDeNovoQuandoOTelefoneJaExisteComDdi() {
        Customer stored = new Customer(tenantId, "Maria", null, null, "5511999999999", null, BigDecimal.ZERO, false,
                Instant.parse("2026-10-30T15:00:00Z"));
        ReflectionTestUtils.setField(stored, "id", UUID.randomUUID());
        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of(stored));
        when(customers.saveAndFlush(stored)).thenReturn(stored);

        UUID id = service.captureFromDelivery("Maria", "(11) 99999-9999", null, null);

        assertThat(id).isEqualTo(stored.getId());
        org.mockito.ArgumentCaptor<java.util.Collection<String>> phones = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(customers).findByTenantIdAndPhoneIn(eq(tenantId), phones.capture());
        assertThat(phones.getValue()).contains("11999999999", "5511999999999");
        verify(loyalty, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void quickCreateCadastraClienteComTelefoneECpfValidos() {
        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of());
        when(customers.existsByTenantIdAndDocument(tenantId, "39053344705")).thenReturn(false);
        when(customers.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerPickerResponse created = service.quickCreate(
                new QuickCustomerRequest("  Ana Souza ", "(11) 98888-7777", "390.533.447-05"));

        org.mockito.ArgumentCaptor<Customer> saved = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(customers).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Ana Souza");
        assertThat(saved.getValue().getPhone()).isEqualTo("11988887777");
        assertThat(saved.getValue().getDocument()).isEqualTo("39053344705");
        assertThat(saved.getValue().getCreditLimit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(saved.getValue().isMarketingConsent()).isFalse();
        assertThat(created.name()).isEqualTo("Ana Souza");
        assertThat(created.phoneHint()).doesNotContain("98888");
        verify(loyalty).save(any(LoyaltyAccount.class));
        verify(events).publishEvent(any(Object.class));
    }

    @Test
    void quickCreateSemCpfAceitaFixoComDdi() {
        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of());
        when(customers.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerPickerResponse created = service.quickCreate(new QuickCustomerRequest("Bar do Zé", "+55 11 3333-4444", " "));

        assertThat(created.name()).isEqualTo("Bar do Zé");
        verify(customers, org.mockito.Mockito.never()).existsByTenantIdAndDocument(any(), any());
    }

    @Test
    void quickCreateRecusaTelefoneOuCpfInvalidosEDuplicados() {
        assertThatThrownBy(() -> service.quickCreate(new QuickCustomerRequest("Ana", "9888-7777", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(error.getDetails()).extracting("field").containsExactly("phone");
                });
        assertThatThrownBy(() -> service.quickCreate(new QuickCustomerRequest("Ana", "11988887777", "111.111.111-11")))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(error.getDetails()).extracting("field").containsExactly("document");
                });
        assertThatThrownBy(() -> service.quickCreate(new QuickCustomerRequest(" ", "11988887777", null)))
                .isInstanceOf(BusinessRuleException.class);

        Customer existing = new Customer(tenantId, "Ana", null, null, "5511988887777", null, BigDecimal.ZERO, false,
                Instant.parse("2026-10-30T15:00:00Z"));
        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of(existing));
        assertThatThrownBy(() -> service.quickCreate(new QuickCustomerRequest("Ana", "(11) 98888-7777", null)))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_VALUE);
                    assertThat(error.getDetails()).extracting("field").containsExactly("phone");
                });

        when(customers.findByTenantIdAndPhoneIn(eq(tenantId), any())).thenReturn(List.of());
        when(customers.existsByTenantIdAndDocument(tenantId, "39053344705")).thenReturn(true);
        assertThatThrownBy(() -> service.quickCreate(new QuickCustomerRequest("Ana", "11988887777", "39053344705")))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.DUPLICATE_VALUE));
        verify(customers, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    void exportAndAnonymize() {
        when(customers.saveAndFlush(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(loyalty.save(any(LoyaltyAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(credits.balanceOf(any())).thenReturn(BigDecimal.ZERO);
        when(loyalty.findByCustomerId(any())).thenReturn(Optional.of(new LoyaltyAccount(tenantId, UUID.randomUUID())));
        when(sales.stats(any())).thenReturn(new SalesCustomerQuery.PurchaseStats(0L, BigDecimal.ZERO,
                null));
        when(addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(any())).thenReturn(List.of());

        var created = service.create(new CustomerRequest("Maria", "39053344705", "a@b.com", "11999999999", "obs",
                new BigDecimal("100.00"), true, null));
        Customer stored = last(created.id());
        when(customers.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));

        var exported = service.export(stored.getId());
        assertThat(exported.email()).isEqualTo("a@b.com");
        assertThat(exported.document()).isEqualTo("39053344705");

        var anonymized = service.anonymize(stored.getId());
        assertThat(anonymized.name()).isEqualTo("Cliente anonimizado");
        assertThat(anonymized.document()).isNull();
        assertThat(anonymized.active()).isFalse();
        assertThatThrownBy(() -> service.anonymize(stored.getId())).isInstanceOf(BusinessRuleException.class);
    }

    private Customer last(UUID ignored) {
        var captor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        org.mockito.Mockito.verify(customers).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
