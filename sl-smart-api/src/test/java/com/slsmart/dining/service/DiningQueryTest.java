package com.slsmart.dining.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.slsmart.dining.domain.DiningTable;
import com.slsmart.dining.domain.Tab;
import com.slsmart.dining.domain.TabType;
import com.slsmart.dining.repository.DiningTableRepository;
import com.slsmart.dining.repository.TabRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DiningQueryTest {

    @Mock
    private TabRepository tabs;
    @Mock
    private DiningTableRepository tables;

    @Test
    void resolvesNumberAndTableName() {
        DiningQuery query = new DiningQuery(tabs, tables);
        UUID tabId = UUID.randomUUID();
        UUID tableId = UUID.randomUUID();
        Tab tab = new Tab(UUID.randomUUID(), UUID.randomUUID(), TabType.TABLE, "C-1", tableId, UUID.randomUUID(),
                null, null, null, 1, null);
        DiningTable table = new DiningTable(tab.getTenantId(), tab.getStoreId(), "Mesa 9", 4, 0, 0);
        when(tabs.findById(tabId)).thenReturn(Optional.of(tab));
        when(tables.findById(tableId)).thenReturn(Optional.of(table));
        assertThat(query.tabNumber(tabId)).isEqualTo("C-1");
        assertThat(query.tableName(tabId)).isEqualTo("Mesa 9");
        when(tabs.findById(tabId)).thenReturn(Optional.empty());
        assertThat(query.tabNumber(tabId)).isNull();
    }
}
