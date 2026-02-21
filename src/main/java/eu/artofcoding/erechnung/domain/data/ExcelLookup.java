package eu.artofcoding.erechnung.domain.data;

import eu.artofcoding.erechnung.application.Configuration;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static eu.artofcoding.erechnung.domain.data.ExcelLookup.ExcelReader.readExcelAsMap;

public final class ExcelLookup {

    private ExcelLookup() {
        throw new AssertionError();
    }

    public static String numberRange(Types type) {
        var results = readExcelAsMap("Nummernkreise", type.deutsch());
        var result = results.getFirst();
        return "%s%s".formatted(result.get("MANDANT"), result.get("PREFIX"));
    }

    public static Map<String, String> tenantData(String tenantId) {
        var results = readExcelAsMap("Mandanten", tenantId);
        return results.getFirst();
    }

    public static Map<String, String> customerData(String customerId) {
        var results = readExcelAsMap("Kunden", customerId);
        return results.getFirst();
    }

    public static Map<String, String> invoiceData(String invoiceId) {
        var results = readExcelAsMap("Rechnungen", invoiceId);
        return results.getFirst();
    }

    public static List<Map<String, String>> lineItemsData(String invoiceId) {
        return readExcelAsMap("Rechnungspositionen", invoiceId);
    }

    private static int toInt(Map<String, String> first, String key) {
        return (int) Double.parseDouble(first.get(key));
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

        static List<Map<String, String>> readExcelAsMap(String sheetName, String searchTerm) {
            var records = new ArrayList<Map<String, String>>();
            try (var fis = Files.newInputStream(Configuration.bookPath());
                 var workbook = new XSSFWorkbook(fis)) {
                var sheet = workbook.getSheet(sheetName);
                var rowIterator = sheet.iterator();
                if (!rowIterator.hasNext()) {
                    throw new RuntimeException("No rows found");
                }
                // Erste Zeile: Spaltenüberschriften lesen
                var headers = readHeader(rowIterator.next());
                while (rowIterator.hasNext()) {
                    var row = rowIterator.next();
                    var rowWithSearchTerm = filterLine(searchTerm, headers, row);
                    if (null != rowWithSearchTerm) {
                        records.add(rowWithSearchTerm);
                    }
                }
            } catch (IOException e) {
                throw new RuntimeException("${Configuration.bookPath()} not found", e);
            }
            return records;
        }

        private static Map<String, String> filterLine(String searchTerm, ArrayList<String> headers, Row row) {
            var rowData = new LinkedHashMap<String, String>();
            var containsSearchTerm = false;
            for (var i = 0; i < headers.size(); i++) {
                var cell = row.getCell(i, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
                var cellValueAsString = getCellValueAsString(cell);
                if (cellValueAsString.startsWith(searchTerm)) {
                    containsSearchTerm = true;
                }
                rowData.put(headers.get(i), cellValueAsString);
            }
            return containsSearchTerm ? rowData : null;
        }

        private static ArrayList<String> readHeader(Row headerRow) {
            var headers = new ArrayList<String>();
            for (var cell : headerRow) {
                headers.add(getCellValueAsString(cell));
            }
            return headers;
        }

        private static String getCellValueAsString(Cell cell) {
            if (cell == null) {
                return "";
            }
            return switch (cell.getCellType()) {
                case STRING -> cell.getStringCellValue();
                case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                        ? DateFormat.getDateInstance().format(cell.getDateCellValue())
                        : String.valueOf(cell.getNumericCellValue());
                case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                case FORMULA -> cell.getCellFormula();
                default -> "";
            };
        }

    }

}
