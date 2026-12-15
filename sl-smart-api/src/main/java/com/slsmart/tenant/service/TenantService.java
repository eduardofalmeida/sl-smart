package com.slsmart.tenant.service;

import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.CnpjValidator;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.dto.CompanyCreateRequest;
import com.slsmart.tenant.dto.CompanyResponse;
import com.slsmart.tenant.dto.CompanyUpdateRequest;
import com.slsmart.tenant.dto.LoyaltySettingsRequest;
import com.slsmart.tenant.dto.LoyaltySettingsResponse;
import com.slsmart.tenant.dto.TenantSummary;
import com.slsmart.tenant.dto.WebhookSecretsResponse;
import com.slsmart.tenant.mapper.TenantMapper;
import com.slsmart.tenant.repository.TenantRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    static final String ENTITY = "TENANT";
    private static final Map<String, String> SORTS = Map.of(
            "tradeName", "tradeName", "createdAt", "createdAt", "status", "status");

    private final TenantRepository repository;
    private final TenantMapper mapper;
    private final AddressMapper addressMapper;
    private final ApplicationEventPublisher events;

    public TenantService(TenantRepository repository, TenantMapper mapper, AddressMapper addressMapper,
                         ApplicationEventPublisher events) {
        this.repository = repository;
        this.mapper = mapper;
        this.addressMapper = addressMapper;
        this.events = events;
    }

    // ---- Empresa do usuário autenticado -------------------------------------------------------

    @Transactional(readOnly = true)
    public CompanyResponse getCurrentCompany() {
        return mapper.toCompanyResponse(loadCurrent());
    }

    @Transactional
    public CompanyResponse updateCurrentCompany(CompanyUpdateRequest request) {
        Tenant tenant = loadCurrent();
        Versions.ensure(tenant, request.version());
        CompanyResponse before = mapper.toCompanyResponse(tenant);
        tenant.updateProfile(request.legalName().trim(), request.tradeName().trim(),
                Normalizers.email(request.email()), Normalizers.phone(request.phone()),
                addressMapper.toEntity(request.address()), request.timezone());
        CompanyResponse after = mapper.toCompanyResponse(repository.saveAndFlush(tenant));
        events.publishEvent(AuditEvent.of(AuditActions.TENANT_UPDATED)
                .entity(ENTITY, tenant.getId()).change(before, after).build());
        return after;
    }

    /** Atualiza o cadastro a partir da plataforma. O CNPJ e a situação não entram neste pedido. */
    @Transactional
    public CompanyResponse updateForPlatform(UUID id, CompanyUpdateRequest request) {
        Tenant tenant = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Empresa"));
        Versions.ensure(tenant, request.version());
        CompanyResponse before = mapper.toCompanyResponse(tenant);
        tenant.updateProfile(request.legalName().trim(), request.tradeName().trim(),
                Normalizers.email(request.email()), Normalizers.phone(request.phone()),
                addressMapper.toEntity(request.address()), request.timezone());
        CompanyResponse after = mapper.toCompanyResponse(repository.saveAndFlush(tenant));
        events.publishEvent(AuditEvent.of(AuditActions.TENANT_UPDATED)
                .entity(ENTITY, tenant.getId()).change(before, after).tenant(tenant.getId()).build());
        return after;
    }

    // ---- Administração da plataforma (modo sistema) -------------------------------------------

    @Transactional
    public Tenant create(CompanyCreateRequest request) {
        String document = CnpjValidator.normalize(request.document());
        if (repository.existsByDocument(document)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe uma empresa com este CNPJ.",
                    List.of(new ErrorDetail("document", "CNPJ já cadastrado.", "Unique")));
        }
        String timezone = Optional.ofNullable(Normalizers.text(request.timezone()))
                .orElse(StoreService.DEFAULT_TIMEZONE);
        Tenant tenant = new Tenant(request.legalName().trim(), request.tradeName().trim(), document, timezone);
        tenant.updateProfile(tenant.getLegalName(), tenant.getTradeName(), Normalizers.email(request.email()),
                Normalizers.phone(request.phone()), addressMapper.toEntity(request.address()), timezone);
        Tenant saved = repository.saveAndFlush(tenant);
        events.publishEvent(AuditEvent.of(AuditActions.TENANT_CREATED)
                .entity(ENTITY, saved.getId())
                .change(null, mapper.toCompanyResponse(saved))
                .tenant(saved.getId())
                .build());
        return saved;
    }

    @Transactional(readOnly = true)
    public PageResponse<CompanyResponse> search(String search, Pageable pageable) {
        String term = Normalizers.text(search);
        String pattern = term == null ? null : "%" + term.toLowerCase(Locale.ROOT) + "%";
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("tradeName"));
        return PageResponse.of(repository.search(pattern, page), mapper::toCompanyResponse);
    }

    @Transactional(readOnly = true)
    public CompanyResponse get(UUID tenantId) {
        return repository.findById(tenantId).map(mapper::toCompanyResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa"));
    }

    @Transactional(readOnly = true)
    public WebhookSecretsResponse currentWebhookSecrets() {
        Tenant tenant = loadCurrent();
        return secrets(tenant);
    }

    @Transactional(readOnly = true)
    public LoyaltySettingsResponse currentLoyalty() {
        return loyaltyOf(loadCurrent());
    }

    @Transactional
    public LoyaltySettingsResponse updateLoyalty(LoyaltySettingsRequest request) {
        Tenant tenant = loadCurrent();
        Versions.ensure(tenant, request.version());
        LoyaltySettingsResponse before = loyaltyOf(tenant);
        tenant.configureLoyalty(request.enabled(), request.reaisPerPoint());
        LoyaltySettingsResponse after = loyaltyOf(repository.saveAndFlush(tenant));
        events.publishEvent(AuditEvent.of(AuditActions.TENANT_UPDATED)
                .entity(ENTITY, tenant.getId()).change(before, after).build());
        return after;
    }

    public WebhookSecretsResponse webhookSecrets(UUID tenantId) {
        return TenantContext.callAsSystem(() -> repository.findById(tenantId).map(TenantService::secrets)
                .orElseThrow(() -> new ResourceNotFoundException("Empresa")));
    }

    private static LoyaltySettingsResponse loyaltyOf(Tenant tenant) {
        return new LoyaltySettingsResponse(tenant.isLoyaltyEnabled(), tenant.getLoyaltyReaisPerPoint(),
                tenant.getVersion());
    }

    private static WebhookSecretsResponse secrets(Tenant tenant) {
        return new WebhookSecretsResponse(tenant.getPaymentWebhookSecret(), tenant.getBillingWebhookSecret(),
                tenant.getMarketplaceWebhookSecret());
    }

    // ---- Consultas para outros módulos ---------------------------------------------------------

    @Transactional(readOnly = true)
    public Optional<TenantSummary> findSummary(UUID tenantId) {
        return repository.findById(tenantId).map(t -> new TenantSummary(t.getId(), t.getTradeName(), t.getStatus()));
    }

    private Tenant loadCurrent() {
        UUID tenantId = TenantContext.requireTenantId();
        return repository.findById(tenantId).orElseThrow(() -> new ResourceNotFoundException("Empresa"));
    }
}
