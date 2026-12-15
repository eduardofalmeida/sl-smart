package com.slsmart.experience.service;

import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.validation.Normalizers;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Resolve texto livre apenas para chaves do catálogo (D-077 + D-102).
 * Não executa SQL nem chama LLM externo — mapeamento local por palavras-chave.
 */
@Component
public class ControlledQueryResolver {

    public String resolve(String key, String prompt) {
        String normalizedKey = Normalizers.text(key);
        if (normalizedKey != null) {
            return normalizedKey.toUpperCase(Locale.ROOT);
        }
        String text = Normalizers.text(prompt);
        if (text == null) {
            throw new BusinessRuleException("Informe a chave da consulta ou um prompt.");
        }
        String lower = text.toLowerCase(Locale.ROOT);
        if (containsAny(lower, "dre", "lucro", "receita", "despesa", "cmv")) {
            return "DRE";
        }
        if (containsAny(lower, "estoque baixo", "reposição", "faltando", "sem estoque", "ruptura")) {
            return "LOW_STOCK";
        }
        if (containsAny(lower, "comanda", "mesa aberta", "tabs")) {
            return "OPEN_TABS";
        }
        if (containsAny(lower, "delivery", "entrega", "pedido aberto")) {
            return "OPEN_DELIVERIES";
        }
        if (containsAny(lower, "mais vendido", "top", "ranking", "produto")) {
            return "TOP_PRODUCTS";
        }
        if (containsAny(lower, "margem", "abc", "curva")) {
            return "MARGIN_ABC";
        }
        if (containsAny(lower, "venda", "faturamento", "hoje", "caixa")) {
            return "SALES_TODAY";
        }
        throw new BusinessRuleException(
                "Não foi possível mapear o prompt a uma consulta segura. Use uma chave do catálogo.");
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
