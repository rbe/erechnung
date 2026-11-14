package eu.artofcoding.erechnung.domain.data;

import eu.artofcoding.erechnung.domain.support.Configuration;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BEZEICHNUNG;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KUNDENR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.MANDANT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PREFIX;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.RECHNUNGNR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_CUSTOMERS;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_LINE_ITEMS;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_NUMBER_RANGES;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_TENANTS;

public final class ExcelLookup {

    private ExcelLookup() {
        throw new AssertionError();
    }

    public static String numberRange(Types type) {
        var result = singleRow(SHEET_NUMBER_RANGES, BEZEICHNUNG, type.deutsch());
        return result.get(MANDANT) + result.get(PREFIX);
    }

    public static Map<String, String> tenantData(String tenantId) {
        return singleRow(SHEET_TENANTS, MANDANT, tenantId);
    }

    public static Map<String, String> customerData(String customerId) {
        return singleRow(SHEET_CUSTOMERS, KUNDENR, customerId);
    }

    public static Map<String, String> invoiceData(String invoiceId) {
        return singleRow(SHEET_INVOICES, RECHNUNGNR, invoiceId);
    }

    public static List<Map<String, String>> lineItemsData(String invoiceId) {
        var rows = rowsWhere(SHEET_LINE_ITEMS, RECHNUNGNR, invoiceId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException(missing(SHEET_LINE_ITEMS, RECHNUNGNR, invoiceId));
        }
        return rows;
    }

    private static Map<String, String> singleRow(String sheetName, String column, String id) {
        var rows = rowsWhere(sheetName, column, id);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException(missing(sheetName, column, id));
        }
        if (rows.size() > 1) {
            throw new IllegalArgumentException(
                    "Multiple rows in sheet %s with %s=%s".formatted(sheetName, column, id));
        }
        return rows.getFirst();
    }

    private static String missing(String sheetName, String column, String id) {
        return "No row in sheet %s with %s=%s".formatted(sheetName, column, id);
    }

    private static List<Map<String, String>> rowsWhere(String sheetName, String column, String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(column + " is empty");
        }
        return ExcelReader.readSheet(sheetName).stream()
                .filter(record -> id.equals(record.get(column)))
                .toList();
    }

    public enum Types {

        TENANTS("Mandanten"),
        CUSTOMERS("Kunden"),
        INVOICES("Rechnungen");

        private final String deutsch;

        Types(String deutsch) {
            this.deutsch = deutsch;
        }

        public String deutsch() {
            return deutsch;
        }

    }

    static final class ExcelReader {

        private static final Map<String, List<Map<String, String>>> CACHE = new ConcurrentHashMap<>();

        private static final DataFormatter FORMATTER = new DataFormatter(Locale.ROOT);

        static List<Map<String, String>> readSheet(String sheetName) {
            return CACHE.computeIfAbsent(sheetName, ExcelReader::loadSheet);
        }

        private static List<Map<String, String>> loadSheet(String sheetName) {
            var records = new ArrayList<Map<String, String>>();
            var bookPath = Configuration.bookPath();
            try (var fis = Files.newInputStream(bookPath);
                 var workbook = new XSSFWorkbook(fis)) {
                var evaluator = workbook.getCreationHelper().createFormulaEvaluator();
                var sheet = workbook.getSheet(sheetName);
                if (null == sheet) {
                    throw new IllegalArgumentException("Sheet %s not found".formatted(sheetName));
                }
                var rowIterator = sheet.iterator();
                if (!rowIterator.hasNext()) {
                    throw new IllegalArgumentException("No rows found in sheet %s".formatted(sheetName));
                }
                var headers = readHeader(rowIterator.next(), evaluator);
                while (rowIterator.hasNext()) {
                    var row = rowIterator.next();
                    var rowData = readRow(headers, row, evaluator);
                    if (rowData.values().stream().anyMatch(value -> !value.isBlank())) {
                        records.add(rowData);
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("%s not found".formatted(bookPath), e);
            }
            return records;
        }

        private static Map<String, String> readRow(List<String> headers, Row row, FormulaEvaluator evaluator) {
            var rowData = new LinkedHashMap<String, String>();
            for (var i = 0; i < headers.size(); i++) {
                var header = headers.get(i);
                if (header.isBlank()) {
                    continue;
                }
                var cell = row.getCell(i, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
                rowData.put(header, cellToString(cell, evaluator));
            }
            return rowData;
        }

        private static List<String> readHeader(Row headerRow, FormulaEvaluator evaluator) {
            var headers = new ArrayList<String>();
            for (var cell : headerRow) {
                headers.add(cellToString(cell, evaluator));
            }
            return headers;
        }

        private static String cellToString(Cell cell, FormulaEvaluator evaluator) {
            if (cell == null || cell.getCellType() == CellType.BLANK) {
                return "";
            }
            if (cell.getCellType() == CellType.FORMULA) {
                var evaluated = evaluator.evaluate(cell);
                if (evaluated == null) {
                    return "";
                }
                if (evaluated.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                    return DateUtil.getLocalDateTime(evaluated.getNumberValue()).toLocalDate().toString();
                }
                return FORMATTER.formatCellValue(cell, evaluator).trim();
            }
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate().toString();
            }
            return FORMATTER.formatCellValue(cell).trim();
        }

    }

}
