package com.slsmart.sales.service;

import com.slsmart.cash.service.CashSessionService;
import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.service.CatalogPosQuery;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.sales.domain.PosFavorite;
import com.slsmart.sales.dto.FavoriteRequest;
import com.slsmart.sales.dto.PosContextResponse;
import com.slsmart.sales.dto.PosItemResponse;
import com.slsmart.sales.repository.PosFavoriteRepository;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PosService {

    private final CashSessionService sessions;
    private final PaymentMethodService paymentMethods;
    private final PosOperatorService operators;
    private final CategoryRepository categories;
    private final PosFavoriteRepository favorites;
    private final CatalogPosQuery catalog;
    private final Clock clock;

    public PosService(CashSessionService sessions, PaymentMethodService paymentMethods, PosOperatorService operators,
                      CategoryRepository categories, PosFavoriteRepository favorites, CatalogPosQuery catalog,
                      Clock clock) {
        this.sessions = sessions;
        this.paymentMethods = paymentMethods;
        this.operators = operators;
        this.categories = categories;
        this.favorites = favorites;
        this.catalog = catalog;
        this.clock = clock;
    }

    @Transactional
    public PosContextResponse context() {
        AppUser user = operators.currentUser();
        List<PosContextResponse.Category> cats = categories();
        List<UUID> favoriteIds = favorites.findByUserIdOrderBySortOrderAsc(user.getId()).stream()
                .map(PosFavorite::getVariantId).toList();
        return new PosContextResponse(
                sessions.current(),
                new PosContextResponse.Operator(user.getMaxDiscountPercent(), user.hasOperationPin()),
                paymentMethods.list().stream().filter(com.slsmart.sales.dto.PaymentMethodResponse::active).toList(),
                cats, favoriteIds);
    }

    /** Categorias ativas da empresa, na ordem do cadastro, para filtrar PDV, comanda e quiosque. */
    @Transactional(readOnly = true)
    public List<PosContextResponse.Category> categories() {
        return categories.findAllByTenantId(TenantContext.requireTenantId(), Sort.by("sortOrder", "name")).stream()
                .filter(Category::isActive)
                .map(category -> new PosContextResponse.Category(category.getId(), category.getName(),
                        category.getParentId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PosItemResponse item(UUID variantId) {
        CatalogPosQuery.PricedLine priced = catalog.requireSellable(variantId);
        return new PosItemResponse(priced.item(), catalog.addonGroupsOf(priced.variant().getProduct()),
                catalog.ingredientNames(priced.variant()));
    }

    @Transactional
    public List<UUID> addFavorite(FavoriteRequest request) {
        catalog.requireSellable(request.variantId());
        UUID userId = CurrentPrincipal.require().subjectId();
        PosFavorite.Key key = new PosFavorite.Key(userId, request.variantId());
        if (favorites.findById(key).isEmpty()) {
            int order = favorites.findByUserIdOrderBySortOrderAsc(userId).size();
            favorites.save(new PosFavorite(TenantContext.requireTenantId(), userId, request.variantId(), order,
                    clock.instant()));
        }
        StoreContext.requireStoreId();
        return favorites.findByUserIdOrderBySortOrderAsc(userId).stream().map(PosFavorite::getVariantId).toList();
    }

    @Transactional
    public List<UUID> removeFavorite(UUID variantId) {
        UUID userId = CurrentPrincipal.require().subjectId();
        favorites.deleteByUserIdAndVariantId(userId, variantId);
        return favorites.findByUserIdOrderBySortOrderAsc(userId).stream().map(PosFavorite::getVariantId).toList();
    }
}
