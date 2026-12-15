package com.slsmart.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.whatsapp.domain.WhatsAppTemplates;
import com.slsmart.whatsapp.repository.WhatsAppTemplateRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WhatsAppTemplateServiceTest {

    @Mock private WhatsAppTemplateRepository templates;
    @Mock private CrossTenantGuard crossTenantGuard;
    private WhatsAppTemplateService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new WhatsAppTemplateService(templates, crossTenantGuard);
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        when(templates.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(templates.findByStoreIdAndCode(any(), any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
    }

    @Test
    void rendersDefaultTemplateVariables() {
        String body = service.render(WhatsAppTemplates.CUSTOMER_NEW, Map.of(
                "store", "Adega",
                "number", "D-1",
                "code", "ABC"));
        assertThat(body).contains("Adega").contains("D-1").contains("ABC");
    }
}
