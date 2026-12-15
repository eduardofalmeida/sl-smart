package com.slsmart.sales.service;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** PIN e limite de desconto do operador autenticado. */
@Service
public class PosOperatorService {

    static final String PDV_DISCOUNT = "PDV_DISCOUNT";
    static final String PDV_CANCEL = "PDV_CANCEL_ITEM";
    static final String CASHIER_WITHDRAW = "CASHIER_WITHDRAW";

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;

    public PosOperatorService(AppUserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public AppUser currentUser() {
        AuthenticatedPrincipal principal = CurrentPrincipal.require();
        return users.findByIdAndTenantId(principal.subjectId(), TenantContext.requireTenantId())
                .orElseThrow(() -> new BusinessRuleException("Operador não encontrado."));
    }

    public void requirePin(AppUser user, String pin) {
        if (!user.hasOperationPin()) {
            return;
        }
        String value = Normalizers.text(pin);
        if (value == null || !passwordEncoder.matches(value, user.getOperationPinHash())) {
            throw new BusinessRuleException("PIN inválido.");
        }
    }

    public void assertDiscount(AppUser user, BigDecimal discount, BigDecimal subtotal, String pin) {
        BigDecimal amount = discount == null ? BigDecimal.ZERO : discount;
        if (amount.signum() <= 0) {
            return;
        }
        AuthenticatedPrincipal principal = CurrentPrincipal.require();
        if (!principal.hasPermission(PDV_DISCOUNT)) {
            throw new BusinessRuleException("Você não tem permissão para aplicar desconto.");
        }
        if (subtotal.signum() <= 0) {
            throw new BusinessRuleException("Não há subtotal para aplicar desconto.");
        }
        BigDecimal percent = amount.multiply(BigDecimal.valueOf(100)).divide(subtotal, 2, RoundingMode.HALF_UP);
        BigDecimal max = user.getMaxDiscountPercent() == null ? BigDecimal.valueOf(100) : user.getMaxDiscountPercent();
        if (percent.compareTo(max) > 0) {
            throw new BusinessRuleException("O desconto ultrapassa o limite de " + max.stripTrailingZeros().toPlainString()
                    + "% deste operador.");
        }
        requirePin(user, pin);
    }

    public void assertWithdraw(AppUser user, String pin) {
        if (!CurrentPrincipal.require().hasPermission(CASHIER_WITHDRAW)) {
            throw new BusinessRuleException("Você não tem permissão para sangria.");
        }
        requirePin(user, pin);
    }

    public void assertCancelCompleted(AppUser user, String pin) {
        if (!CurrentPrincipal.require().hasPermission(PDV_CANCEL)) {
            throw new BusinessRuleException("Você não tem permissão para cancelar venda concluída.");
        }
        requirePin(user, pin);
    }
}
