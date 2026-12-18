package com.slsmart.sales.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.cash.service.CashSessionService;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.LoginCredentials;
import com.slsmart.sales.dto.FavoriteRequest;
import com.slsmart.sales.repository.PosFavoriteRepository;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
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
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class PosServiceTest {

    @Mock
    private CashSessionService sessions;
    @Mock
    private PaymentMethodService paymentMethods;
    @Mock
    private PosOperatorService operators;
    @Mock
    private CategoryRepository categories;
    @Mock
    private PosFavoriteRepository favorites;
    @Mock
    private CatalogPosQuery catalog;

    private PosService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PosService(sessions, paymentMethods, operators, categories, favorites, catalog,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void contextReturnsOperatorLimitsWithoutSession() {
        AppUser user = new AppUser(tenantId, "caixa@empresa.test", "Caixa", null,
                new LoginCredentials("{noop}x", false, Instant.parse("2026-10-30T12:00:00Z")));
        when(operators.currentUser()).thenReturn(user);
        when(categories.findAllByTenantId(tenantId, Sort.by("sortOrder", "name"))).thenReturn(List.of());
        when(favorites.findByUserIdOrderBySortOrderAsc(user.getId())).thenReturn(List.of());
        when(sessions.current()).thenReturn(null);
        when(paymentMethods.list()).thenReturn(List.of());
        var context = service.context();
        assertThat(context.session()).isNull();
        assertThat(context.operator().hasOperationPin()).isFalse();
    }

    @Test
    void categoriesListOnlyActiveOnesInRegistrationOrder() {
        com.slsmart.catalog.domain.Category drinks =
                new com.slsmart.catalog.domain.Category(tenantId, null, "Bebidas", null, 0);
        com.slsmart.catalog.domain.Category beers =
                new com.slsmart.catalog.domain.Category(tenantId, UUID.randomUUID(), "Cervejas", null, 1);
        com.slsmart.catalog.domain.Category retired =
                new com.slsmart.catalog.domain.Category(tenantId, null, "Antiga", null, 2);
        retired.deactivate();
        when(categories.findAllByTenantId(tenantId, Sort.by("sortOrder", "name")))
                .thenReturn(List.of(drinks, beers, retired));

        var result = service.categories();

        assertThat(result).extracting(com.slsmart.sales.dto.PosContextResponse.Category::name)
                .containsExactly("Bebidas", "Cervejas");
        assertThat(result.get(1).parentId()).isEqualTo(beers.getParentId());
    }

    @Test
    void itemAndFavorites() {
        var product = new com.slsmart.catalog.domain.Product(tenantId, com.slsmart.catalog.domain.ProductType.STANDARD,
                new com.slsmart.catalog.domain.ProductDetails(UUID.randomUUID(), "Pilsen", null,
                        com.slsmart.catalog.domain.MeasureUnit.UN, true, true, null, false, false, null, null, null));
        var variant = product.addVariant();
        UUID variantId = variant.getId();
        var item = new com.slsmart.catalog.dto.StoreItem(variantId, product.getId(), "Pilsen", null, "Pilsen",
                null, List.of(), null, null, com.slsmart.catalog.domain.ProductType.STANDARD,
                com.slsmart.catalog.domain.MeasureUnit.UN, false, false, new java.math.BigDecimal("8.90"),
                new java.math.BigDecimal("8.90"), new java.math.BigDecimal("8.90"), null, null);
        when(catalog.requireSellable(variantId)).thenReturn(new CatalogPosQuery.PricedLine(item, variant, List.of()));
        when(catalog.addonGroupsOf(product)).thenReturn(List.of());
        assertThat(service.item(variantId).item().displayName()).isEqualTo("Pilsen");

        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .claim("principalType", PrincipalType.USER.name())
                .claim("tenantId", tenantId.toString())
                .claim("roles", List.of("CASHIER"))
                .claim("permissions", List.of("PDV_ACCESS"))
                .claim("storeIds", List.of(storeId.toString()))
                .claim("pwdChange", false)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        when(favorites.findById(any())).thenReturn(Optional.empty());
        when(favorites.findByUserIdOrderBySortOrderAsc(any())).thenReturn(List.of());
        assertThat(service.addFavorite(new FavoriteRequest(variantId))).isEmpty();
        assertThat(service.removeFavorite(variantId)).isEmpty();
        SecurityContextHolder.clearContext();
    }
}
