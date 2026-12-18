package com.slsmart.customers.service;

import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.domain.CustomerAddress;
import com.slsmart.customers.domain.LoyaltyAccount;
import com.slsmart.customers.dto.CustomerAddressRequest;
import com.slsmart.customers.dto.CustomerAddressResponse;
import com.slsmart.customers.dto.CustomerExportResponse;
import com.slsmart.customers.dto.CustomerPickerResponse;
import com.slsmart.customers.dto.CustomerRequest;
import com.slsmart.customers.dto.CustomerResponse;
import com.slsmart.customers.dto.QuickCustomerRequest;
import com.slsmart.customers.repository.CustomerAddressRepository;
import com.slsmart.customers.repository.CustomerCreditRepository;
import com.slsmart.customers.repository.CustomerRepository;
import com.slsmart.customers.repository.LoyaltyAccountRepository;
import com.slsmart.sales.service.SalesCustomerQuery;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Address;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.privacy.PersonalDataErasure;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.BrazilianDocuments;
import com.slsmart.shared.validation.CnpjValidator;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    static final String ENTITY = "CUSTOMER";
    static final String RESOURCE = "Cliente";
    private static final Map<String, String> SORTS = Map.of("name", "name", "createdAt", "createdAt");

    private final CustomerRepository customers;
    private final CustomerAddressRepository addresses;
    private final LoyaltyAccountRepository loyalty;
    private final CustomerCreditRepository credits;
    private final SalesCustomerQuery sales;
    private final AddressMapper addressMapper;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CustomerService(CustomerRepository customers, CustomerAddressRepository addresses,
                           LoyaltyAccountRepository loyalty, CustomerCreditRepository credits, SalesCustomerQuery sales,
                           AddressMapper addressMapper, CrossTenantGuard crossTenantGuard,
                           ApplicationEventPublisher events, Clock clock) {
        this.customers = customers;
        this.addresses = addresses;
        this.loyalty = loyalty;
        this.credits = credits;
        this.sales = sales;
        this.addressMapper = addressMapper;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> list(String search, Boolean active, Pageable pageable) {
        return PageResponse.of(matching(search, active, pageable), this::toResponse);
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerPickerResponse> listPicker(String search, Boolean active, Pageable pageable) {
        return PageResponse.of(matching(search, active, pageable), this::toPicker);
    }

    private Page<Customer> matching(String search, Boolean active, Pageable pageable) {
        UUID tenantId = TenantContext.requireTenantId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("name"));
        return customers.search(tenantId, pattern(search), digits(search), active, page);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(UUID id) {
        return toResponse(load(id));
    }

    @Transactional(readOnly = true)
    public CustomerPickerResponse picker(UUID id) {
        return toPicker(load(id));
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String name = request.name().trim();
        String document = document(request.document());
        ensureDocumentAvailable(tenantId, document, null);
        Customer customer = customers.saveAndFlush(new Customer(tenantId, name, document,
                Normalizers.email(request.email()), Normalizers.phone(request.phone()),
                Normalizers.text(request.notes()), request.creditLimit(),
                Boolean.TRUE.equals(request.marketingConsent()), clock.instant()));
        loyalty.save(new LoyaltyAccount(tenantId, customer.getId()));
        CustomerResponse response = toResponse(customer);
        events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_CREATED).entity(ENTITY, customer.getId())
                .change(null, auditView(customer)).build());
        return response;
    }

    /**
     * Cadastro rápido do balcão ou da comanda (D-121): nome, telefone válido e CPF opcional com dígitos
     * verificadores. Recusa telefone ou CPF já cadastrados para não duplicar o cliente; quem opera deve
     * buscá-lo e vinculá-lo. Limite de fiado nasce zerado e o consentimento de marketing, desligado.
     */
    @Transactional
    public CustomerPickerResponse quickCreate(QuickCustomerRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String name = Normalizers.text(request.name());
        String phone = Normalizers.phone(request.phone());
        if (name == null) {
            throw new BusinessRuleException("Informe o nome do cliente.");
        }
        if (!BrazilianDocuments.isValidPhone(phone)) {
            throw invalid("phone", "Informe um telefone com DDD válido.");
        }
        String cpf = Normalizers.text(request.document()) == null ? null
                : CnpjValidator.normalize(request.document().trim());
        if (cpf != null && !BrazilianDocuments.isValidCpf(cpf)) {
            throw invalid("document", "Informe um CPF válido.");
        }
        if (findByPhone(tenantId, phone) != null) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um cliente com este telefone.",
                    List.of(new ErrorDetail("phone", "Busque o cliente pelo telefone para vinculá-lo.", "Duplicate")));
        }
        ensureDocumentAvailable(tenantId, cpf, null);
        Customer customer = customers.saveAndFlush(new Customer(tenantId, name, cpf, null, phone, null, null,
                false, clock.instant()));
        loyalty.save(new LoyaltyAccount(tenantId, customer.getId()));
        Map<String, Object> view = auditView(customer);
        view.put("source", "QUICK");
        events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_CREATED).entity(ENTITY, customer.getId())
                .change(null, view).build());
        return toPicker(customer);
    }

    private static ApiException invalid(String field, String message) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, message,
                List.of(new ErrorDetail(field, message, "Invalid")));
    }

    /**
     * Cria ou atualiza o contato a partir do checkout do delivery (documento ou telefone).
     * Não altera limite de crédito nem consentimento de marketing.
     */
    @Transactional
    public UUID captureFromDelivery(String name, String phone, String rawDocument, Address deliveryAddress) {
        UUID tenantId = TenantContext.requireTenantId();
        String normalizedName = Normalizers.text(name);
        String normalizedPhone = Normalizers.phone(phone);
        if (normalizedName == null || normalizedPhone == null) {
            throw new BusinessRuleException("Nome e telefone do cliente são obrigatórios.");
        }
        String document = optionalDocument(rawDocument);
        Instant now = clock.instant();
        Customer existing = findByPhone(tenantId, normalizedPhone);
        if (existing == null && document != null) {
            existing = customers.findByTenantIdAndDocument(tenantId, document)
                    .filter(customer -> !customer.anonymized())
                    .orElse(null);
        }
        Customer saved;
        if (existing == null) {
            ensureDocumentAvailable(tenantId, document, null);
            saved = customers.saveAndFlush(new Customer(tenantId, normalizedName, document, null, normalizedPhone,
                    "Cadastro automático pelo delivery", BigDecimal.ZERO, false, now));
            loyalty.save(new LoyaltyAccount(tenantId, saved.getId()));
            events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_CREATED).entity(ENTITY, saved.getId()).build());
        } else {
            String nextDocument = existing.getDocument();
            if (nextDocument == null && document != null
                    && !customers.existsByTenantIdAndDocumentAndIdNot(tenantId, document, existing.getId())) {
                nextDocument = document;
            }
            existing.update(normalizedName, nextDocument, existing.getEmail(), normalizedPhone, existing.getNotes(),
                    existing.getCreditLimit(), existing.isMarketingConsent(), now);
            if (!existing.isActive()) {
                existing.activate();
            }
            saved = customers.saveAndFlush(existing);
            events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_UPDATED).entity(ENTITY, saved.getId()).build());
        }
        rememberDeliveryAddress(saved, deliveryAddress);
        return saved.getId();
    }

    private void rememberDeliveryAddress(Customer customer, Address deliveryAddress) {
        if (deliveryAddress == null || deliveryAddress.getStreet() == null || deliveryAddress.getCity() == null) {
            return;
        }
        List<CustomerAddress> current = addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(customer.getId());
        for (CustomerAddress row : current) {
            Address address = row.getAddress();
            if (address != null
                    && equalsIgnoreCase(address.getStreet(), deliveryAddress.getStreet())
                    && equalsIgnoreCase(address.getNumber(), deliveryAddress.getNumber())
                    && equalsIgnoreCase(address.getZipCode(), deliveryAddress.getZipCode())) {
                row.update(row.getLabel(), row.isDefaultAddress(), deliveryAddress);
                addresses.save(row);
                return;
            }
        }
        boolean makeDefault = current.isEmpty();
        addresses.saveAndFlush(new CustomerAddress(customer.getTenantId(), customer.getId(), "Delivery", makeDefault,
                deliveryAddress));
    }

    private static boolean equalsIgnoreCase(String left, String right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.equalsIgnoreCase(right);
    }

    /** Documento opcional do delivery: inválido ou vazio vira nulo (não bloqueia o pedido). */
    static String optionalDocument(String value) {
        String text = Normalizers.text(value);
        if (text == null) {
            return null;
        }
        String compact = CnpjValidator.normalize(text);
        if (compact.length() != 11 && compact.length() != 14) {
            return null;
        }
        return compact;
    }

    @Transactional
    public CustomerResponse update(UUID id, CustomerRequest request) {
        Customer customer = load(id);
        Versions.ensure(customer, request.version());
        String name = request.name().trim();
        String document = document(request.document());
        ensureDocumentAvailable(customer.getTenantId(), document, id);
        Map<String, Object> before = auditView(customer);
        customer.update(name, document, Normalizers.email(request.email()), Normalizers.phone(request.phone()),
                Normalizers.text(request.notes()), request.creditLimit(),
                Boolean.TRUE.equals(request.marketingConsent()), clock.instant());
        CustomerResponse after = toResponse(customers.saveAndFlush(customer));
        events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_UPDATED).entity(ENTITY, id)
                .change(before, auditView(customer)).build());
        return after;
    }

    @Transactional
    public CustomerResponse activate(UUID id) {
        Customer customer = load(id);
        if (!customer.isActive()) {
            customer.activate();
            events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_ACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(customers.saveAndFlush(customer));
    }

    @Transactional
    public CustomerResponse deactivate(UUID id) {
        Customer customer = load(id);
        if (customer.isActive()) {
            customer.deactivate();
            events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_DEACTIVATED).entity(ENTITY, id).build());
        }
        return toResponse(customers.saveAndFlush(customer));
    }

    @Transactional
    public CustomerExportResponse export(UUID id) {
        Customer customer = load(id);
        CustomerExportResponse response = new CustomerExportResponse(customer.getId(), customer.getName(),
                customer.getDocument(), customer.getEmail(), customer.getPhone(), customer.getNotes(),
                customer.isMarketingConsent(), customer.getConsentAt(), customer.isActive(),
                addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(customer.getId()).stream()
                        .map(this::toAddress).toList(),
                clock.instant());
        events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_EXPORTED).entity(ENTITY, id).build());
        return response;
    }

    @Transactional
    public CustomerResponse anonymize(UUID id) {
        Customer customer = load(id);
        List<String> tokens = new ArrayList<>();
        addToken(tokens, customer.getPhone());
        addToken(tokens, customer.getDocument());
        addToken(tokens, customer.getEmail());
        events.publishEvent(new PersonalDataErasure(tokens));
        customer.anonymize();
        addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(id).forEach(CustomerAddress::anonymize);
        CustomerResponse response = toResponse(customers.saveAndFlush(customer));
        events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_ANONYMIZED).entity(ENTITY, id)
                .change(null, auditView(customer)).build());
        return response;
    }

    @Transactional
    public CustomerAddressResponse addAddress(UUID customerId, CustomerAddressRequest request) {
        Customer customer = load(customerId);
        Address address = requireAddress(request);
        if (Boolean.TRUE.equals(request.defaultAddress())) {
            addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(customerId).forEach(CustomerAddress::clearDefault);
        }
        CustomerAddress saved = addresses.saveAndFlush(new CustomerAddress(customer.getTenantId(), customerId,
                request.label().trim(), Boolean.TRUE.equals(request.defaultAddress()), address));
        events.publishEvent(AuditEvent.of(AuditActions.CUSTOMER_UPDATED).entity(ENTITY, customerId).build());
        return toAddress(saved);
    }

    @Transactional
    public CustomerAddressResponse updateAddress(UUID customerId, UUID addressId, CustomerAddressRequest request) {
        load(customerId);
        CustomerAddress row = addresses.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> crossTenantGuard.notFound("CUSTOMER_ADDRESS", addressId, "Endereço"));
        if (Boolean.TRUE.equals(request.defaultAddress())) {
            addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(customerId).stream()
                    .filter(item -> !item.getId().equals(addressId))
                    .forEach(CustomerAddress::clearDefault);
        }
        row.update(request.label().trim(), Boolean.TRUE.equals(request.defaultAddress()), requireAddress(request));
        return toAddress(addresses.saveAndFlush(row));
    }

    @Transactional
    public void deleteAddress(UUID customerId, UUID addressId) {
        load(customerId);
        CustomerAddress row = addresses.findByIdAndCustomerId(addressId, customerId)
                .orElseThrow(() -> crossTenantGuard.notFound("CUSTOMER_ADDRESS", addressId, "Endereço"));
        addresses.delete(row);
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> names(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<UUID> present = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (present.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        return customers.findAllById(present).stream()
                .filter(customer -> tenantId.equals(customer.getTenantId()))
                .collect(Collectors.toMap(Customer::getId, Customer::getName, (left, right) -> left));
    }

    public Customer requireActive(UUID id) {
        Customer customer = load(id);
        if (!customer.isActive()) {
            throw new BusinessRuleException("O cliente está inativo.");
        }
        return customer;
    }

    Customer load(UUID id) {
        return customers.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    LoyaltyAccount loyaltyOf(UUID customerId) {
        return loyalty.findByCustomerId(customerId)
                .orElseGet(() -> loyalty.save(new LoyaltyAccount(TenantContext.requireTenantId(), customerId)));
    }

    private CustomerPickerResponse toPicker(Customer customer) {
        return new CustomerPickerResponse(customer.getId(), customer.getName(), phoneHint(customer.getPhone()),
                customer.isActive());
    }

    private static Map<String, Object> auditView(Customer customer) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("active", customer.isActive());
        view.put("marketingConsent", customer.isMarketingConsent());
        if (customer.getCreditLimit() != null) {
            view.put("creditLimit", customer.getCreditLimit());
        }
        return view;
    }

    private static void addToken(List<String> tokens, String value) {
        if (value != null && value.length() >= 8 && !tokens.contains(value)) {
            tokens.add(value);
        }
    }

    private static String phoneHint(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() < 4) {
            return null;
        }
        return "••••" + digits.substring(digits.length() - 4);
    }

    Optional<Customer> findActiveByPhone(String phone) {
        if (phone == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(findByPhone(TenantContext.requireTenantId(), phone))
                .filter(Customer::isActive);
    }

    /** Mesmo número com máscara, “+” ou DDI 55 conta como o cliente já cadastrado. */
    private Customer findByPhone(UUID tenantId, String phone) {
        List<String> variants = Normalizers.phoneVariants(phone);
        if (variants.isEmpty()) {
            return null;
        }
        return customers.findByTenantIdAndPhoneIn(tenantId, variants).stream()
                .filter(customer -> !customer.anonymized())
                .findFirst()
                .orElse(null);
    }

    private CustomerResponse toResponse(Customer customer) {
        BigDecimal balance = credits.balanceOf(customer.getId());
        if (balance == null) {
            balance = BigDecimal.ZERO.setScale(2);
        }
        int points = loyalty.findByCustomerId(customer.getId()).map(LoyaltyAccount::getPoints).orElse(0);
        SalesCustomerQuery.PurchaseStats stats = sales.stats(customer.getId());
        long count = stats.count();
        BigDecimal average = count == 0 ? BigDecimal.ZERO.setScale(2)
                : stats.total().divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        Instant last = stats.lastPurchaseAt();
        return new CustomerResponse(customer.getId(), customer.getName(), customer.getDocument(), customer.getEmail(),
                customer.getPhone(), customer.getNotes(), customer.getCreditLimit(), balance,
                customer.getCreditLimit().subtract(balance), points, customer.isMarketingConsent(),
                customer.getConsentAt(), customer.isActive(), last, average, count,
                addresses.findByCustomerIdOrderByDefaultAddressDescLabelAsc(customer.getId()).stream()
                        .map(this::toAddress).toList(),
                customer.getCreatedAt(), customer.getUpdatedAt(), customer.getVersion());
    }

    private CustomerAddressResponse toAddress(CustomerAddress address) {
        return new CustomerAddressResponse(address.getId(), address.getLabel(), address.isDefaultAddress(),
                addressMapper.toDto(address.getAddress()), address.getVersion());
    }

    private Address requireAddress(CustomerAddressRequest request) {
        Address address = addressMapper.toEntity(request.address());
        if (address == null) {
            throw new BusinessRuleException("Informe o endereço do cliente.");
        }
        return address;
    }

    private void ensureDocumentAvailable(UUID tenantId, String document, UUID currentId) {
        if (document == null) {
            return;
        }
        boolean taken = currentId == null
                ? customers.existsByTenantIdAndDocument(tenantId, document)
                : customers.existsByTenantIdAndDocumentAndIdNot(tenantId, document, currentId);
        if (taken) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um cliente com este documento.",
                    List.of(new ErrorDetail("document", "Já existe um cliente com este documento.", "Duplicate")));
        }
    }

    static String document(String value) {
        String text = Normalizers.text(value);
        if (text == null) {
            return null;
        }
        String compact = CnpjValidator.normalize(text);
        if (compact.length() != 11 && compact.length() != 14) {
            throw new BusinessRuleException("Informe um CPF (11) ou CNPJ (14) válido.");
        }
        return compact;
    }

    private static String pattern(String search) {
        if (search == null || search.isBlank()) {
            return "";
        }
        return "%" + search.trim().toLowerCase() + "%";
    }

    private static String digits(String search) {
        if (search == null || search.isBlank()) {
            return "";
        }
        String compact = search.replaceAll("[^0-9A-Za-z]", "").toUpperCase();
        return compact.isBlank() ? "" : compact;
    }
}
