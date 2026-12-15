package com.slsmart.reports.service;

import com.lowagie.text.Document;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.slsmart.reports.dto.ReportKind;
import com.slsmart.reports.dto.ReportTable;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

@Service
public class ReportExportService {

    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    public record FileContent(String fileName, String contentType, byte[] bytes) {
    }

    private final ReportService reports;
    private final ApplicationEventPublisher events;

    public ReportExportService(ReportService reports, ApplicationEventPublisher events) {
        this.reports = reports;
        this.events = events;
    }

    public FileContent export(ReportKind kind, Instant from, Instant to, boolean allStores, String format) {
        ReportTable table = reports.table(kind, from, to, allStores);
        String kindName = format == null ? "xlsx" : format.toLowerCase(Locale.ROOT);
        FileContent file = switch (kindName) {
            case "csv" -> csv(table);
            case "xlsx" -> xlsx(table);
            case "pdf" -> pdf(table);
            default -> throw new BusinessRuleException("Formato de exportação inválido. Use csv, xlsx ou pdf.");
        };
        events.publishEvent(AuditEvent.of(AuditActions.REPORT_EXPORTED)
                .entity("REPORT", java.util.UUID.randomUUID())
                .change(null, Map.of(
                        "kind", kind.name(),
                        "format", kindName,
                        "rows", table.rows().size(),
                        "from", String.valueOf(from),
                        "to", String.valueOf(to),
                        "allStores", allStores))
                .build());
        return file;
    }

    private static FileContent csv(ReportTable table) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(UTF8_BOM);
            CSVPrinter printer = new CSVPrinter(new OutputStreamWriter(out, StandardCharsets.UTF_8),
                    CSVFormat.DEFAULT);
            printer.printRecord(table.headers());
            for (List<String> row : table.rows()) {
                printer.printRecord(row.stream().map(ReportExportService::safe).toList());
            }
            printer.flush();
            return new FileContent(fileName(table, "csv"), "text/csv; charset=UTF-8", out.toByteArray());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static FileContent xlsx(ReportTable table) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(); Workbook wb = new Workbook(out, "SL Smart", "1.0")) {
            Worksheet sheet = wb.newWorksheet(table.kind().name());
            for (int col = 0; col < table.headers().size(); col++) {
                sheet.value(0, col, table.headers().get(col));
            }
            int rowNum = 1;
            for (List<String> row : table.rows()) {
                for (int col = 0; col < row.size(); col++) {
                    sheet.value(rowNum, col, safe(row.get(col)));
                }
                rowNum++;
            }
            wb.finish();
            return new FileContent(fileName(table, "xlsx"),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static FileContent pdf(ReportTable table) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph("Relatório " + table.kind().name()));
            document.add(new Paragraph(table.from() + " — " + table.to()));
            PdfPTable pdf = new PdfPTable(Math.max(table.headers().size(), 1));
            table.headers().forEach(pdf::addCell);
            for (List<String> row : table.rows()) {
                row.forEach(cell -> pdf.addCell(cell == null ? "" : cell));
            }
            document.add(pdf);
            document.close();
            return new FileContent(fileName(table, "pdf"), "application/pdf", out.toByteArray());
        } catch (Exception ex) {
            throw new IllegalStateException("Falha ao gerar PDF.", ex);
        }
    }

    private static String fileName(ReportTable table, String ext) {
        return "relatorio-" + table.kind().name().toLowerCase(Locale.ROOT) + "." + ext;
    }

    private static String safe(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@') {
            return "'" + value;
        }
        return value;
    }
}
