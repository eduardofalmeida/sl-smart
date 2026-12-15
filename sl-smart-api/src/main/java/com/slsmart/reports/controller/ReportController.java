package com.slsmart.reports.controller;

import com.slsmart.reports.dto.DashboardResponse;
import com.slsmart.reports.dto.ReportKind;
import com.slsmart.reports.dto.ReportTable;
import com.slsmart.reports.service.DashboardService;
import com.slsmart.reports.service.ReportExportService;
import com.slsmart.reports.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Dashboard e relatórios", description = "Indicadores e exportação CSV/XLSX/PDF")
public class ReportController {

    private final DashboardService dashboard;
    private final ReportService reports;
    private final ReportExportService export;

    public ReportController(DashboardService dashboard, ReportService reports, ReportExportService export) {
        this.dashboard = dashboard;
        this.reports = reports;
        this.export = export;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('REPORTS_VIEW')")
    @Operation(summary = "Dashboard gerencial")
    public DashboardResponse dashboard(@RequestParam Instant from, @RequestParam Instant to,
                                       @RequestParam(defaultValue = "false") boolean allStores) {
        return dashboard.dashboard(from, to, allStores);
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('REPORTS_VIEW')")
    @Operation(summary = "Relatório tabular")
    public ReportTable report(@RequestParam ReportKind kind, @RequestParam Instant from, @RequestParam Instant to,
                              @RequestParam(defaultValue = "false") boolean allStores) {
        return reports.table(kind, from, to, allStores);
    }

    @GetMapping("/reports/export")
    @PreAuthorize("hasAuthority('REPORTS_VIEW')")
    @Operation(summary = "Exportar relatório", description = "format: csv, xlsx ou pdf")
    public ResponseEntity<byte[]> export(@RequestParam ReportKind kind, @RequestParam Instant from,
                                         @RequestParam Instant to,
                                         @RequestParam(defaultValue = "false") boolean allStores,
                                         @RequestParam(defaultValue = "xlsx") String format) {
        ReportExportService.FileContent file = export.export(kind, from, to, allStores, format);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType().split(";")[0].trim()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName()).build().toString())
                .body(file.bytes());
    }
}
