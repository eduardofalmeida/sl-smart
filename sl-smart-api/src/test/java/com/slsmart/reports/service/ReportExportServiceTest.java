package com.slsmart.reports.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.slsmart.reports.dto.ReportKind;
import com.slsmart.reports.dto.ReportTable;
import com.slsmart.shared.exception.BusinessRuleException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class ReportExportServiceTest {

    @Mock private ReportService reports;
    @Mock private ApplicationEventPublisher events;
    private ReportExportService service;
    private final Instant from = Instant.parse("2026-10-01T00:00:00Z");
    private final Instant to = Instant.parse("2026-11-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        service = new ReportExportService(reports, events);
        when(reports.table(ReportKind.SALES, from, to, false)).thenReturn(new ReportTable(ReportKind.SALES, from, to,
                List.of("Número", "Total"), List.of(List.of("V-1", "10.00"), List.of("=CMD", "1.00"))));
    }

    @Test
    void exportsCsvXlsxAndPdfAndRejectsUnknownFormat() {
        var csv = service.export(ReportKind.SALES, from, to, false, "csv");
        assertThat(csv.fileName()).endsWith(".csv");
        assertThat(new String(csv.bytes())).contains("V-1").contains("'=CMD");

        var xlsx = service.export(ReportKind.SALES, from, to, false, "xlsx");
        assertThat(xlsx.contentType()).contains("spreadsheet");
        assertThat(xlsx.bytes().length).isGreaterThan(20);

        var pdf = service.export(ReportKind.SALES, from, to, false, "pdf");
        assertThat(pdf.contentType()).isEqualTo("application/pdf");
        assertThat(pdf.bytes()).startsWith("%PDF".getBytes());

        assertThatThrownBy(() -> service.export(ReportKind.SALES, from, to, false, "xml"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
