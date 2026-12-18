package com.slsmart.whatsapp.service;

import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.whatsapp.domain.WhatsAppTemplate;
import com.slsmart.whatsapp.domain.WhatsAppTemplates;
import com.slsmart.whatsapp.dto.WhatsAppDtos;
import com.slsmart.whatsapp.repository.WhatsAppTemplateRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WhatsAppTemplateService {

    /** Resumo do fechamento do dia (D-128): {summary} é montado pelo sistema. */
    private static final String DAILY_BODY = "*{title}* — {store}, {date}\n{summary}";

    private static final List<Seed> SEEDS = List.of(
            new Seed(WhatsAppTemplates.STORE_NEW, "Novo pedido",
                    "Novo pedido {number} na {store}. Cliente: {customer}. Total: {total}. Itens: {items}."),
            new Seed(WhatsAppTemplates.CUSTOMER_NEW, "Pedido recebido",
                    "{store}: recebemos o pedido {number}. Acompanhe com o código {code}."),
            new Seed(WhatsAppTemplates.CUSTOMER_ACCEPTED, "Pedido aceito",
                    "{store}: seu pedido {number} foi aceito e já está em preparo. Código {code}."),
            new Seed(WhatsAppTemplates.CUSTOMER_PREPARING, "Em preparo",
                    "{store}: o pedido {number} entrou em preparo. Código {code}."),
            new Seed(WhatsAppTemplates.CUSTOMER_READY, "Pedido pronto",
                    "{store}: o pedido {number} está pronto. Código {code}."),
            new Seed(WhatsAppTemplates.CUSTOMER_REJECTED, "Pedido recusado",
                    "{store}: não conseguimos aceitar o pedido {number}. {reason}"),
            new Seed(WhatsAppTemplates.CUSTOMER_DISPATCHED, "Saiu para entrega",
                    "{store}: o pedido {number} saiu para entrega. Código {code}."),
            new Seed(WhatsAppTemplates.CUSTOMER_DELIVERED, "Pedido entregue",
                    "{store}: obrigado! O pedido {number} foi entregue. Avalie seu atendimento."),
            new Seed(WhatsAppTemplates.CUSTOMER_CANCELLED, "Pedido cancelado",
                    "{store}: o pedido {number} foi cancelado. {reason}"),
            new Seed(WhatsAppTemplates.CAMPAIGN, "Campanha",
                    "{store}: {title}\n{body}"),
            new Seed(WhatsAppTemplates.DAILY_FINANCIAL, "Resumo do dia — financeiro", DAILY_BODY),
            new Seed(WhatsAppTemplates.DAILY_STOCK, "Resumo do dia — estoque", DAILY_BODY),
            new Seed(WhatsAppTemplates.DAILY_OPERATIONS, "Resumo do dia — operação", DAILY_BODY));

    private final WhatsAppTemplateRepository templates;
    private final CrossTenantGuard crossTenantGuard;

    public WhatsAppTemplateService(WhatsAppTemplateRepository templates, CrossTenantGuard crossTenantGuard) {
        this.templates = templates;
        this.crossTenantGuard = crossTenantGuard;
    }

    @Transactional
    public List<WhatsAppDtos.Template> list() {
        seed();
        return templates.findByStoreIdOrderByCodeAsc(StoreContext.requireStoreId()).stream()
                .map(WhatsAppDtos.Template::of).toList();
    }

    @Transactional
    public WhatsAppDtos.Template update(UUID id, WhatsAppDtos.TemplateUpdate request) {
        WhatsAppTemplate row = templates.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound("WHATSAPP_TEMPLATE", id, "Modelo de mensagem"));
        Versions.ensure(row, request.version());
        row.update(request.name(), request.body(), request.active());
        return WhatsAppDtos.Template.of(templates.saveAndFlush(row));
    }

    @Transactional
    public String render(String code, Map<String, String> variables) {
        seed();
        WhatsAppTemplate template = templates.findByStoreIdAndCode(StoreContext.requireStoreId(), code).orElse(null);
        String body = template == null || !template.isActive()
                ? SEEDS.stream().filter(seed -> seed.code.equals(code)).map(seed -> seed.body).findFirst()
                        .orElse(code)
                : template.getBody();
        String rendered = body;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            rendered = rendered.replace("{" + entry.getKey() + "}", entry.getValue() == null ? "" : entry.getValue());
        }
        return rendered;
    }

    private void seed() {
        UUID storeId = StoreContext.requireStoreId();
        UUID tenantId = TenantContext.requireTenantId();
        boolean created = false;
        for (Seed seed : SEEDS) {
            if (templates.findByStoreIdAndCode(storeId, seed.code).isEmpty()) {
                templates.save(new WhatsAppTemplate(tenantId, storeId, seed.code, seed.name, seed.body));
                created = true;
            }
        }
        if (created) {
            templates.flush();
        }
    }

    private record Seed(String code, String name, String body) {
    }
}
