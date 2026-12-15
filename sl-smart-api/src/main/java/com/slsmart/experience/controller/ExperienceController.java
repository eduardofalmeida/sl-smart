package com.slsmart.experience.controller;

import com.slsmart.experience.dto.AssistantAnswer;
import com.slsmart.experience.dto.AssistantAskRequest;
import com.slsmart.experience.dto.AssistantQuery;
import com.slsmart.experience.dto.ReplenishmentItem;
import com.slsmart.experience.dto.UpsellItem;
import com.slsmart.experience.service.AssistantService;
import com.slsmart.experience.service.InsightService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Experiência", description = "Reposição, upsell e assistente com consultas pré-definidas")
public class ExperienceController {

    private final InsightService insights;
    private final AssistantService assistant;

    public ExperienceController(InsightService insights, AssistantService assistant) {
        this.insights = insights;
        this.assistant = assistant;
    }

    @GetMapping("/insights/replenishment")
    @PreAuthorize("hasAuthority('INVENTORY_VIEW')")
    @Operation(summary = "Sugestão de reposição")
    public List<ReplenishmentItem> replenishment() {
        return insights.replenishment();
    }

    @GetMapping("/insights/upsell")
    @PreAuthorize("hasAnyAuthority('PDV_ACCESS','CATALOG_VIEW')")
    @Operation(summary = "Itens frequentemente vendidos juntos")
    public List<UpsellItem> upsell(@RequestParam UUID variantId) {
        return insights.upsell(variantId);
    }

    @GetMapping("/assistant/queries")
    @PreAuthorize("hasAuthority('REPORTS_VIEW')")
    @Operation(summary = "Consultas pré-definidas do assistente")
    public List<AssistantQuery> queries() {
        return assistant.catalog();
    }

    @PostMapping("/assistant/ask")
    @PreAuthorize("hasAuthority('REPORTS_VIEW')")
    @Operation(summary = "Executar consulta pré-definida")
    public AssistantAnswer ask(@Valid @RequestBody AssistantAskRequest request) {
        return assistant.ask(request);
    }
}
