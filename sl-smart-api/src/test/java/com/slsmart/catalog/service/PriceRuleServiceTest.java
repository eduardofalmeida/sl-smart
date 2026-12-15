package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.DiscountType;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.PriceRule;
import com.slsmart.catalog.domain.PriceRuleTarget;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.dto.PriceRuleFilter;
import com.slsmart.catalog.dto.PriceRuleRequest;
import com.slsmart.catalog.dto.PriceRuleResponse;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.PriceRuleRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.security.TokenClaims;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.tenant.dto.StoreSummary;
import com.slsmart.tenant.domain.StoreType;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PriceRuleServiceTest {

    @Mock
    private PriceRuleRepository repository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductVariantRepository variantRepository;
    @Mock
    private CategoryRepository categoryRepository;
    @Mock
    private StoreService storeService;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private PriceRuleService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PriceRuleService(repository, productRepository, variantRepository, categoryRepository,
                storeService, crossTenantGuard, events);
        TenantContext.enterTenant(tenantId);
        authenticate(Set.of(AppUser.OWNER_ROLE), Set.of(storeId));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void createRejectsInvalidDiscountScheduleAndUnknownTargets() {
        when(productRepository.findAllByTenantIdAndIdIn(eq(tenantId), anyCollection())).thenReturn(List.of());

        assertThatThrownBy(() -> service.create(request(DiscountType.PERCENT, "0", null, null, "17:00", "20:00")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(request(DiscountType.PERCENT, "101", null, null, null, null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(request(DiscountType.AMOUNT, "0", null, null, null, null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(request(DiscountType.PERCENT, "10",
                LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 1), null, null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(request(DiscountType.PERCENT, "10", null, null, "17:00", null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(request(DiscountType.PERCENT, "10", null, null, "17:00", "17:00")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.create(request(DiscountType.PERCENT, "10", null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getDetails().get(0).field()).startsWith("targets"));
    }

    @Test
    void nonOwnerCannotCreateForAllStoresOrInaccessibleStore() {
        authenticate(Set.of("CASHIER"), Set.of(storeId));
        assertThatThrownBy(() -> service.create(request(DiscountType.FIXED_PRICE, "8.00", null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getDetails().get(0).field()).isEqualTo("storeIds"));

        PriceRuleRequest otherStore = new PriceRuleRequest("Promo", null, DiscountType.AMOUNT, new BigDecimal("1.00"),
                null, null, Set.of(), null, null,
                List.of(new PriceRuleRequest.Target(PriceRuleTarget.Kind.PRODUCT, productId)),
                List.of(UUID.randomUUID()), null);
        assertThatThrownBy(() -> service.create(otherStore)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void ownerCreatesUpdatesListsGetsAndTogglesWithVariantAndCategoryTargets() {
        stubLookups();
        when(repository.saveAndFlush(any(PriceRule.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(storeService.summaries(eq(tenantId), any())).thenReturn(
                List.of(new StoreSummary(storeId, "Adega", "adega", StoreType.ADEGA, true)));

        PriceRuleRequest createRequest = new PriceRuleRequest("Happy hour", "Chopp", DiscountType.PERCENT,
                new BigDecimal("10"), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31),
                Set.of(DayOfWeek.FRIDAY), LocalTime.of(17, 0, 30), LocalTime.of(20, 0),
                List.of(new PriceRuleRequest.Target(PriceRuleTarget.Kind.PRODUCT, productId),
                        new PriceRuleRequest.Target(PriceRuleTarget.Kind.VARIANT, variantId),
                        new PriceRuleRequest.Target(PriceRuleTarget.Kind.CATEGORY, categoryId)),
                List.of(storeId), null);
        PriceRuleResponse created = service.create(createRequest);
        assertThat(created.name()).isEqualTo("Happy hour");
        assertThat(created.targets()).extracting(PriceRuleResponse.Target::name)
                .contains("Chopp", "Chopp — 300 ml", "Bebidas");

        PriceRule stored = lastSaved();
        ReflectionTestUtils.setField(stored, "version", 1L);
        when(repository.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(stored)));

        assertThat(service.get(stored.getId()).id()).isEqualTo(stored.getId());
        PageResponse<PriceRuleResponse> page = service.list(new PriceRuleFilter("happy", true), PageRequest.of(0, 20));
        assertThat(page.content()).hasSize(1);

        PriceRuleRequest updateRequest = new PriceRuleRequest("Happy hour 2", null, DiscountType.AMOUNT,
                new BigDecimal("2.00"), null, null, Set.of(), null, null,
                List.of(new PriceRuleRequest.Target(PriceRuleTarget.Kind.PRODUCT, productId)),
                List.of(storeId), 1L);
        assertThat(service.update(stored.getId(), updateRequest).name()).isEqualTo("Happy hour 2");

        stored.deactivate();
        assertThat(service.activate(stored.getId()).active()).isTrue();
        assertThat(service.activate(stored.getId()).active()).isTrue();
        assertThat(service.deactivate(stored.getId(), "fim da campanha").active()).isFalse();
        assertThat(service.deactivate(stored.getId(), null).active()).isFalse();
    }

    @Test
    void nonOwnerCannotSeeOrManageRulesOfOtherStores() {
        PriceRule foreign = new PriceRule(tenantId);
        foreign.update("Outra loja", null, DiscountType.PERCENT, new BigDecimal("10"),
                new com.slsmart.catalog.domain.PriceSchedule(null, null, 127, null, null));
        foreign.replaceTargets(List.of(new PriceRule.TargetRef(PriceRuleTarget.Kind.PRODUCT, productId)));
        foreign.replaceStores(Set.of(UUID.randomUUID()));
        when(repository.findByIdAndTenantId(foreign.getId(), tenantId)).thenReturn(Optional.of(foreign));

        authenticate(Set.of("MANAGER"), Set.of(storeId));
        assertThatThrownBy(() -> service.get(foreign.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.activate(foreign.getId())).isInstanceOf(AccessDeniedException.class);

        PriceRule allStores = new PriceRule(tenantId);
        allStores.update("Todas", null, DiscountType.PERCENT, new BigDecimal("5"),
                new com.slsmart.catalog.domain.PriceSchedule(null, null, 127, null, null));
        allStores.replaceTargets(List.of(new PriceRule.TargetRef(PriceRuleTarget.Kind.PRODUCT, productId)));
        when(repository.findByIdAndTenantId(allStores.getId(), tenantId)).thenReturn(Optional.of(allStores));
        assertThatThrownBy(() -> service.deactivate(allStores.getId(), null)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void missingRuleIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndTenantId(id, tenantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("PRICE_RULE", id, "Promoção")).thenReturn(new ResourceNotFoundException("Promoção"));
        assertThatThrownBy(() -> service.get(id))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    private PriceRule lastSaved() {
        var captor = org.mockito.ArgumentCaptor.forClass(PriceRule.class);
        verify(repository, org.mockito.Mockito.atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private void stubLookups() {
        Product product = org.mockito.Mockito.mock(Product.class);
        when(product.getId()).thenReturn(productId);
        when(product.getName()).thenReturn("Chopp");
        when(productRepository.findAllByTenantIdAndIdIn(eq(tenantId), anyCollection())).thenReturn(List.of(product));

        Category category = org.mockito.Mockito.mock(Category.class);
        when(category.getId()).thenReturn(categoryId);
        when(category.getName()).thenReturn("Bebidas");
        when(categoryRepository.findAllByTenantIdAndIdIn(eq(tenantId), anyCollection())).thenReturn(List.of(category));

        when(variantRepository.findRefs(eq(tenantId), anyCollection())).thenReturn(List.of(
                new VariantRef(variantId, productId, "Chopp", "300 ml", "CH-300", MeasureUnit.UN, ProductType.STANDARD,
                        true, true, true, true, new BigDecimal("20.00"), null)));
    }

    private PriceRuleRequest request(DiscountType type, String value, LocalDate start, LocalDate end,
                                     String startTime, String endTime) {
        return new PriceRuleRequest("Promo", null, type, new BigDecimal(value), start, end, Set.of(),
                startTime == null ? null : LocalTime.parse(startTime),
                endTime == null ? null : LocalTime.parse(endTime),
                List.of(new PriceRuleRequest.Target(PriceRuleTarget.Kind.PRODUCT, productId)),
                List.of(), null);
    }

    private void authenticate(Set<String> roles, Set<UUID> stores) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .claim(TokenClaims.PRINCIPAL_TYPE, PrincipalType.USER.name())
                .claim(TokenClaims.TENANT_ID, tenantId.toString())
                .claim(TokenClaims.ROLES, List.copyOf(roles))
                .claim(TokenClaims.PERMISSIONS, List.of())
                .claim(TokenClaims.STORE_IDS, stores.stream().map(UUID::toString).toList())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
