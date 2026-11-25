package eu.artofcoding.erechnung.domain.data;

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

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.support.Configuration;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Date1904Support;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaError;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class ExcelLookup {

    private ExcelLookup() {
        throw new AssertionError();
    }

    /**
     * Returns the number-range prefix for {@code tenantId} and {@code type}. Nummernkreise keeps
     * one row per tenant. A missing Prefix is left out.
     */
    public static String numberRange(Types type, String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalArgumentException(MANDANT + " is empty");
        }
        var rows =
                ExcelReader.readSheet(SHEET_NUMBER_RANGES).stream()
                        .filter(record -> type.deutsch().equals(record.get(BEZEICHNUNG)))
                        .filter(record -> tenantId.equals(record.get(MANDANT)))
                        .toList();
        if (rows.isEmpty()) {
            throw new IllegalArgumentException(
                    "No row in sheet %s with %s=%s and %s=%s"
                            .formatted(
                                    SHEET_NUMBER_RANGES,
                                    BEZEICHNUNG,
                                    type.deutsch(),
                                    MANDANT,
                                    tenantId));
        }
        if (rows.size() > 1) {
            throw new IllegalArgumentException(
                    "Multiple rows in sheet %s with %s=%s and %s=%s"
                            .formatted(
                                    SHEET_NUMBER_RANGES,
                                    BEZEICHNUNG,
                                    type.deutsch(),
                                    MANDANT,
                                    tenantId));
        }
        var row = rows.getFirst();
        return text(row, MANDANT) + text(row, PREFIX);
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

    private static String text(Map<String, String> row, String column) {
        var value = row.get(column);
        return value == null ? "" : value;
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

        private static final Object CACHE_LOCK = new Object();

        private static volatile WorkbookSnapshot snapshot;

        static List<Map<String, String>> readSheet(String sheetName) {
            var bookPath = Configuration.bookPath().toAbsolutePath().normalize();
            long modifiedNanos;
            long size;
            try {
                var attributes = Files.readAttributes(bookPath, BasicFileAttributes.class);
                modifiedNanos = attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS);
                size = attributes.size();
            } catch (IOException e) {
                throw readFailure(bookPath, e);
            }
            var current = currentSnapshot(bookPath, modifiedNanos, size);
            return current.sheets.computeIfAbsent(sheetName, name -> loadSheet(bookPath, name));
        }

        private static WorkbookSnapshot currentSnapshot(
                Path bookPath, long modifiedNanos, long size) {
            var current = snapshot;
            if (current != null && current.matches(bookPath, modifiedNanos, size)) {
                return current;
            }
            synchronized (CACHE_LOCK) {
                current = snapshot;
                if (current == null || !current.matches(bookPath, modifiedNanos, size)) {
                    current = new WorkbookSnapshot(bookPath, modifiedNanos, size);
                    snapshot = current;
                }
                return current;
            }
        }

        private static List<Map<String, String>> loadSheet(Path bookPath, String sheetName) {
            var records = new ArrayList<Map<String, String>>();
            var formatter = new DataFormatter(Locale.ROOT);
            try (var fis = Files.newInputStream(bookPath);
                    var workbook = new XSSFWorkbook(fis)) {
                var evaluator = workbook.getCreationHelper().createFormulaEvaluator();
                var sheet = workbook.getSheet(sheetName);
                if (sheet == null) {
                    throw new IllegalArgumentException("Sheet %s not found".formatted(sheetName));
                }
                var rowIterator = sheet.iterator();
                if (!rowIterator.hasNext()) {
                    throw new IllegalArgumentException(
                            "No rows found in sheet %s".formatted(sheetName));
                }
                var headers = readHeader(rowIterator.next(), evaluator, formatter);
                while (rowIterator.hasNext()) {
                    var row = rowIterator.next();
                    var rowData = readRow(headers, row, evaluator, formatter);
                    if (rowData.values().stream().anyMatch(value -> !value.isBlank())) {
                        records.add(rowData);
                    }
                }
            } catch (IOException e) {
                throw readFailure(bookPath, e);
            }
            return records;
        }

        private static IllegalStateException readFailure(Path bookPath, IOException failure) {
            if (failure instanceof NoSuchFileException) {
                return new IllegalStateException("%s not found".formatted(bookPath), failure);
            }
            return new IllegalStateException("Could not read " + bookPath, failure);
        }

        private static Map<String, String> readRow(
                List<String> headers,
                Row row,
                FormulaEvaluator evaluator,
                DataFormatter formatter) {
            var rowData = new LinkedHashMap<String, String>();
            for (var i = 0; i < headers.size(); i++) {
                var header = headers.get(i);
                if (header.isBlank()) {
                    continue;
                }
                var cell = row.getCell(i, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
                rowData.put(header, cellToString(cell, evaluator, formatter));
            }
            return rowData;
        }

        private static List<String> readHeader(
                Row headerRow, FormulaEvaluator evaluator, DataFormatter formatter) {
            var headers = new ArrayList<String>();
            var lastColumn = headerRow.getLastCellNum();
            for (var column = 0; column < lastColumn; column++) {
                var cell = headerRow.getCell(column, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                headers.add(cellToString(cell, evaluator, formatter));
            }
            return headers;
        }

        private static String cellToString(
                Cell cell, FormulaEvaluator evaluator, DataFormatter formatter) {
            if (cell == null || cell.getCellType() == CellType.BLANK) {
                return "";
            }
            if (cell.getCellType() == CellType.ERROR) {
                throw formulaError(cell, cell.getErrorCellValue());
            }
            if (cell.getCellType() == CellType.FORMULA) {
                var evaluated = evaluator.evaluate(cell);
                if (evaluated == null) {
                    return "";
                }
                if (evaluated.getCellType() == CellType.ERROR) {
                    throw formulaError(cell, evaluated.getErrorValue());
                }
                if (evaluated.getCellType() == CellType.NUMERIC
                        && DateUtil.isCellDateFormatted(cell)) {
                    return DateUtil.getLocalDateTime(
                                    evaluated.getNumberValue(), uses1904Window(cell))
                            .toLocalDate()
                            .toString();
                }
                return formatter.formatCellValue(cell, evaluator).trim();
            }
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate().toString();
            }
            return formatter.formatCellValue(cell).trim();
        }

        private static boolean uses1904Window(Cell cell) {
            var workbook = cell.getSheet().getWorkbook();
            return workbook instanceof Date1904Support support && support.isDate1904();
        }

        private static InvoiceException formulaError(Cell cell, byte errorCode) {
            var token = FormulaError.forInt(errorCode).getString();
            return new InvoiceException(
                    "Formula error %s in cell %s"
                            .formatted(token, cell.getAddress().formatAsString()));
        }

        private static final class WorkbookSnapshot {

            private final Path path;

            private final long modifiedNanos;

            private final long size;

            private final Map<String, List<Map<String, String>>> sheets = new ConcurrentHashMap<>();

            private WorkbookSnapshot(Path path, long modifiedNanos, long size) {
                this.path = path;
                this.modifiedNanos = modifiedNanos;
                this.size = size;
            }

            private boolean matches(Path path, long modifiedNanos, long size) {
                return this.path.equals(path)
                        && this.modifiedNanos == modifiedNanos
                        && this.size == size;
            }
        }
    }
}
