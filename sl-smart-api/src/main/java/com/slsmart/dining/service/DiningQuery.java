package com.slsmart.dining.service;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consultas de comanda/mesa usadas pela cozinha, sem ciclo com TabService. */
@Service
public class DiningQuery {

    private final TabRepository tabs;
    private final DiningTableRepository tables;

    public DiningQuery(TabRepository tabs, DiningTableRepository tables) {
        this.tabs = tabs;
        this.tables = tables;
    }

    @Transactional(readOnly = true)
    public String tabNumber(UUID tabId) {
        return tabs.findById(tabId).map(Tab::getNumber).orElse(null);
    }

    @Transactional(readOnly = true)
    public String tableName(UUID tabId) {
        return tabs.findById(tabId)
                .map(Tab::getDiningTableId)
                .flatMap(tables::findById)
                .map(DiningTable::getName)
                .orElse(null);
    }
}
