package com.slsmart.whatsapp.domain;

/** Modelos do resumo do fechamento do dia (D-128); cada um vira uma mensagem com modelo editável. */
public enum DailySummaryModel {
    FINANCIAL(WhatsAppTemplates.DAILY_FINANCIAL, "Resumo financeiro"),
    STOCK(WhatsAppTemplates.DAILY_STOCK, "Resumo de estoque"),
    OPERATIONS(WhatsAppTemplates.DAILY_OPERATIONS, "Resumo da operação");

    private final String templateCode;
    private final String title;

    DailySummaryModel(String templateCode, String title) {
        this.templateCode = templateCode;
        this.title = title;
    }

    public String templateCode() {
        return templateCode;
    }

    public String title() {
        return title;
    }
}
