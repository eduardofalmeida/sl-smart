package com.slsmart.sales.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.domain.LoginCredentials;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class PosOperatorServiceTest {

    @Mock
    private AppUserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;

    private PosOperatorService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private AppUser user;

    @BeforeEach
    void setUp() {
        service = new PosOperatorService(users, passwordEncoder);
        TenantContext.enterTenant(tenantId);
        user = new AppUser(tenantId, "caixa@empresa.test", "Caixa", null,
                new LoginCredentials("{noop}x", false, Instant.parse("2026-10-30T12:00:00Z")));
        authenticate(List.of("PDV_DISCOUNT", "CASHIER_WITHDRAW", "PDV_CANCEL_ITEM"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void discountRequiresPermissionLimitAndPin() {
        AppUser withoutDiscount = user;
        authenticate(List.of("PDV_ACCESS"));
        assertThatThrownBy(() -> service.assertDiscount(withoutDiscount, new BigDecimal("1.00"),
                new BigDecimal("10.00"), null)).isInstanceOf(BusinessRuleException.class);

        authenticate(List.of("PDV_DISCOUNT"));
        user.updatePosSettings(new BigDecimal("10.00"), null);
        assertThatThrownBy(() -> service.assertDiscount(user, new BigDecimal("2.00"), new BigDecimal("10.00"), null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("limite");

        user.updatePosSettings(new BigDecimal("50.00"), "{hash}");
        when(passwordEncoder.matches("1234", "{hash}")).thenReturn(false);
        assertThatThrownBy(() -> service.assertDiscount(user, new BigDecimal("1.00"), new BigDecimal("10.00"), "1234"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("PIN");
    }

    @Test
    void withdrawAndCancelCheckPermission() {
        authenticate(List.of("PDV_ACCESS"));
        assertThatThrownBy(() -> service.assertWithdraw(user, null)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.assertCancelCompleted(user, null)).isInstanceOf(BusinessRuleException.class);
    }

    private void authenticate(List<String> permissions) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .subject(userId.toString())
                .claim("principalType", PrincipalType.USER.name())
                .claim("tenantId", tenantId.toString())
                .claim("roles", List.of("CASHIER"))
                .claim("permissions", permissions)
                .claim("storeIds", List.of(UUID.randomUUID().toString()))
                .claim("pwdChange", false)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
