package com.slsmart.catalog.service;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.dhatim.fastexcel.reader.Sheet;

/**
 * Leitura e escrita da planilha de catálogo (CSV UTF-8 com BOM, e XLSX). Células que começam com
 * {@code =}, {@code +}, {@code -} ou {@code @} recebem aspas na exportação, para o Excel não as tratar
 * como fórmula.
 */
public final class CatalogWorkbook {

    public static final int MAX_ROWS = 5_000;
    static final String SHEET_NAME = "Catalogo";
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    public record Line(int rowNumber, Map<CatalogColumn, String> values) {
        public String get(CatalogColumn column) {
            return values.getOrDefault(column, "");
        }
    }

    public record FileContent(String fileName, String contentType, byte[] bytes) {
    }

    private CatalogWorkbook() {
    }

    public static List<Line> parse(String fileName, byte[] content) {
        if (content == null || content.length == 0) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "O arquivo está vazio.",
                    List.of(new ErrorDetail("file", "O arquivo está vazio.", "Empty")));
        }
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        try {
            if (name.endsWith(".xlsx")) {
                return parseXlsx(content);
            }
            if (name.endsWith(".csv") || name.endsWith(".txt")) {
                return parseCsv(content);
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Não foi possível ler o arquivo.",
                    List.of(new ErrorDetail("file", "Arquivo inválido ou corrompido.", "Malformed")));
        }
        throw new ApiException(ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Envie um arquivo CSV ou XLSX.",
                List.of(new ErrorDetail("file", "Extensão não suportada. Use .csv ou .xlsx.", "Type")));
    }

    public static FileContent write(List<Map<CatalogColumn, String>> rows, String format) {
        String kind = format == null ? "xlsx" : format.toLowerCase(Locale.ROOT);
        return switch (kind) {
            case "csv" -> new FileContent("catalogo-produtos.csv", "text/csv; charset=UTF-8", writeCsv(rows));
            case "xlsx" -> new FileContent("catalogo-produtos.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", writeXlsx(rows));
            default -> throw new ApiException(ErrorCode.VALIDATION_ERROR, "Formato inválido.",
                    List.of(new ErrorDetail("format", "Use csv ou xlsx.", "Type")));
        };
    }

    public static List<Map<CatalogColumn, String>> exampleRows() {
        Map<CatalogColumn, String> row = new EnumMap<>(CatalogColumn.class);
        row.put(CatalogColumn.CATEGORIA, "Bebidas");
        row.put(CatalogColumn.SUBCATEGORIA, "Cervejas");
        row.put(CatalogColumn.NOME, "Cerveja Pilsen 600ml");
        row.put(CatalogColumn.DESCRICAO, "Long neck");
        row.put(CatalogColumn.UNIDADE, "UN");
        row.put(CatalogColumn.VENDAVEL, "sim");
        row.put(CatalogColumn.CONTROLA_ESTOQUE, "sim");
        row.put(CatalogColumn.ESTOQUE_MINIMO, "6");
        row.put(CatalogColumn.MAIORIDADE, "sim");
        row.put(CatalogColumn.ENVIA_COZINHA, "nao");
        row.put(CatalogColumn.NCM, "22030000");
        row.put(CatalogColumn.TAGS, "gelada;promocao");
        row.put(CatalogColumn.VARIACAO, "");
        row.put(CatalogColumn.CODIGO, "CERV-PILS-600");
        row.put(CatalogColumn.PRECO, "9.90");
        row.put(CatalogColumn.CUSTO, "5.40");
        row.put(CatalogColumn.CODIGOS_BARRAS, "4006381333931");
        row.put(CatalogColumn.ATIVO, "sim");
        return List.of(row);
    }

    // ---- CSV ------------------------------------------------------------------------------------

    private static List<Line> parseCsv(byte[] content) throws IOException {
        byte[] bytes = stripBom(content);
        try (Reader reader = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
             CSVParser parser = CSV_READ.parse(reader)) {
            Map<CatalogColumn, Integer> columns = mapHeaders(parser.getHeaderNames(), 1);
            List<Line> lines = new ArrayList<>();
            int rowNumber = 1;
            for (CSVRecord record : parser) {
                rowNumber++;
                if (record.size() == 1 && CatalogValues.text(record.get(0)).isEmpty()) {
                    continue;
                }
                lines.add(toLine(rowNumber, columns, index -> index < record.size() ? record.get(index) : ""));
            }
            return finish(lines);
        }
    }

    private static byte[] writeCsv(List<Map<CatalogColumn, String>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(UTF8_BOM);
        try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSV_WRITE)) {
            for (Map<CatalogColumn, String> row : rows) {
                List<String> values = new ArrayList<>();
                for (CatalogColumn column : CatalogColumn.values()) {
                    values.add(guard(row.getOrDefault(column, "")));
                }
                printer.printRecord(values);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }

    private static final CSVFormat CSV_READ = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setTrim(true)
            .setIgnoreEmptyLines(true)
            .setIgnoreHeaderCase(true)
            .get();

    private static final CSVFormat CSV_WRITE = CSVFormat.DEFAULT.builder()
            .setHeader(CatalogColumn.headers())
            .get();

    // ---- XLSX -----------------------------------------------------------------------------------

    private static List<Line> parseXlsx(byte[] content) throws IOException {
        try (ReadableWorkbook workbook = new ReadableWorkbook(new ByteArrayInputStream(content))) {
            Sheet sheet = workbook.getFirstSheet();
            if (sheet == null) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "A planilha não tem abas.",
                        List.of(new ErrorDetail("file", "A planilha está vazia.", "Empty")));
            }
            List<Line> lines = new ArrayList<>();
            Map<CatalogColumn, Integer> columns = null;
            try (var rows = sheet.openStream()) {
                for (Row row : (Iterable<Row>) rows::iterator) {
                    int rowNumber = row.getRowNum();
                    if (columns == null) {
                        columns = mapHeaders(rowCells(row), rowNumber);
                        continue;
                    }
                    if (isBlank(row)) {
                        continue;
                    }
                    Map<CatalogColumn, Integer> mapping = columns;
                    lines.add(toLine(rowNumber, mapping, index -> cellText(row, index)));
                }
            }
            if (columns == null) {
                throw new ApiException(ErrorCode.VALIDATION_ERROR, "A planilha não tem cabeçalho.",
                        List.of(new ErrorDetail("file", "Informe a primeira linha com os nomes das colunas.", "Header")));
            }
            return finish(lines);
        }
    }

    private static byte[] writeXlsx(List<Map<CatalogColumn, String>> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             Workbook workbook = new Workbook(out, "SL Smart", "1.0")) {
            Worksheet sheet = workbook.newWorksheet(SHEET_NAME);
            CatalogColumn[] columns = CatalogColumn.values();
            for (int col = 0; col < columns.length; col++) {
                sheet.value(0, col, columns[col].header());
            }
            for (int i = 0; i < rows.size(); i++) {
                Map<CatalogColumn, String> row = rows.get(i);
                for (int col = 0; col < columns.length; col++) {
                    sheet.value(i + 1, col, guard(row.getOrDefault(columns[col], "")));
                }
            }
            workbook.finish();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    // ---- Cabeçalho e linhas ---------------------------------------------------------------------

    private static Map<CatalogColumn, Integer> mapHeaders(List<String> headers, int rowNumber) {
        Map<String, CatalogColumn> index = CatalogColumn.index();
        Map<CatalogColumn, Integer> mapped = new EnumMap<>(CatalogColumn.class);
        for (int i = 0; i < headers.size(); i++) {
            CatalogColumn column = index.get(CatalogColumn.normalize(headers.get(i)));
            if (column != null) {
                mapped.putIfAbsent(column, i);
            }
        }
        if (!mapped.containsKey(CatalogColumn.NOME) || !mapped.containsKey(CatalogColumn.CATEGORIA)
                || !mapped.containsKey(CatalogColumn.PRECO)) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Cabeçalho incompleto.",
                    List.of(new ErrorDetail("file",
                            "A linha " + rowNumber + " deve ter as colunas categoria, nome e preco.", "Header")));
        }
        return mapped;
    }

    private static Line toLine(int rowNumber, Map<CatalogColumn, Integer> columns, ColumnReader reader) {
        Map<CatalogColumn, String> values = new EnumMap<>(CatalogColumn.class);
        for (CatalogColumn column : CatalogColumn.values()) {
            Integer index = columns.get(column);
            values.put(column, index == null ? "" : CatalogValues.text(reader.read(index)));
        }
        return new Line(rowNumber, values);
    }

    private static List<Line> finish(List<Line> lines) {
        if (lines.size() > MAX_ROWS) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE,
                    "A planilha tem mais de " + MAX_ROWS + " linhas de dados.", List.of());
        }
        if (lines.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "A planilha não tem linhas de dados.",
                    List.of(new ErrorDetail("file", "Inclua ao menos um produto abaixo do cabeçalho.", "Empty")));
        }
        return lines;
    }

    private static List<String> rowCells(Row row) {
        List<String> cells = new ArrayList<>();
        int last = row.getCellCount();
        for (int i = 0; i < last; i++) {
            cells.add(cellText(row, i));
        }
        return cells;
    }

    private static boolean isBlank(Row row) {
        return rowCells(row).stream().allMatch(String::isBlank);
    }

    private static String cellText(Row row, int index) {
        Optional<Cell> cell = row.getOptionalCell(index);
        if (cell.isEmpty()) {
            return "";
        }
        Cell value = cell.get();
        if (value.getType() == CellType.NUMBER) {
            BigDecimal number = value.asNumber();
            return number == null ? "" : number.stripTrailingZeros().toPlainString();
        }
        if (value.getType() == CellType.BOOLEAN) {
            Boolean flag = value.asBoolean();
            return Boolean.TRUE.equals(flag) ? "sim" : "nao";
        }
        String text = value.getText();
        return text == null ? "" : text;
    }

    private static String guard(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@') {
            return "'" + value;
        }
        return value;
    }

    private static byte[] stripBom(byte[] content) {
        if (content.length >= 3 && content[0] == UTF8_BOM[0] && content[1] == UTF8_BOM[1] && content[2] == UTF8_BOM[2]) {
            byte[] without = new byte[content.length - 3];
            System.arraycopy(content, 3, without, 0, without.length);
            return without;
        }
        return content;
    }

    @FunctionalInterface
    private interface ColumnReader {
        String read(int index);
    }
}
