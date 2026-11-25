package eu.artofcoding.erechnung.domain.data;

// id: ADR-0003

import static eu.artofcoding.erechnung.domain.data.ExcelColumns.BEZEICHNUNG;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.FIRMA;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.FIRMA1;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.KUNDENR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.MANDANT;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PLZ;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.PREFIX;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.RECHNUNGNR;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.RECHNUNGSDATUM;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_CUSTOMERS;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_NUMBER_RANGES;
import static eu.artofcoding.erechnung.domain.data.ExcelColumns.SHEET_TENANTS;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.CUSTOMERS;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.Types.INVOICES;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.customerData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.invoiceData;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.numberRange;
import static eu.artofcoding.erechnung.domain.data.ExcelLookup.tenantData;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.support.Configuration;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExcelLookupTest {

    private static final String BOOK_PATH = "erechnung.book.path";

    @TempDir Path tempDir;

    private String originalBookPath;

    @BeforeEach
    void rememberBookPath() throws Exception {
        originalBookPath = configuration().getProperty(BOOK_PATH);
    }

    @AfterEach
    void restoreBookPath() throws Exception {
        if (originalBookPath != null) {
            configuration().setProperty(BOOK_PATH, originalBookPath);
        }
    }

    @Test
    @DisplayName("A value after a missing header cell stays under its own column")
    void should_map_later_columns_when_a_header_cell_is_missing() throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_TENANTS);
            writeHeaders(sheet.createRow(0), MANDANT, null, FIRMA);
            var data = sheet.createRow(1);
            data.createCell(0).setCellValue("1");
            data.createCell(1).setCellValue("SHOULD_NOT_BE_FIRMA");
            data.createCell(2).setCellValue("Nordlicht GmbH");
        });

        assertEquals("Nordlicht GmbH", tenantData("1").get(FIRMA));
    }

    @Test
    @DisplayName("The key column is found when a header cell before it was never created")
    void should_find_the_row_when_the_key_header_follows_a_gap() throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_TENANTS);
            writeHeaders(sheet.createRow(0), null, MANDANT, FIRMA);
            var data = sheet.createRow(1);
            data.createCell(1).setCellValue("7");
            data.createCell(2).setCellValue("Acme");
        });

        assertEquals("Acme", tenantData("7").get(FIRMA));
    }

    @Test
    @DisplayName("Each tenant keeps its own invoice prefix when the range name is shared")
    void should_return_the_matching_prefix_when_another_tenant_has_the_same_range()
            throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_NUMBER_RANGES);
            writeHeaders(sheet.createRow(0), MANDANT, PREFIX, BEZEICHNUNG);
            writeRange(sheet.createRow(1), "1", "42", CUSTOMERS.deutsch());
            writeRange(sheet.createRow(2), "1", "52", INVOICES.deutsch());
            writeRange(sheet.createRow(3), "2", "77", INVOICES.deutsch());
        });

        assertEquals("152", numberRange(INVOICES, "1"));
        assertEquals("277", numberRange(INVOICES, "2"));
        assertEquals("142", numberRange(CUSTOMERS, "1"));
    }

    @Test
    @DisplayName("A missing Prefix column does not become the text null")
    void should_leave_out_prefix_when_the_prefix_column_is_missing() throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_NUMBER_RANGES);
            writeHeaders(sheet.createRow(0), MANDANT, BEZEICHNUNG);
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("1");
            row.createCell(1).setCellValue(INVOICES.deutsch());
        });

        assertEquals("1", numberRange(INVOICES, "1"));
    }

    @Test
    @DisplayName("A missing Mandant column does not become the text null")
    void should_reject_the_range_when_the_mandant_column_is_missing() throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_NUMBER_RANGES);
            writeHeaders(sheet.createRow(0), BEZEICHNUNG, PREFIX);
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue(INVOICES.deutsch());
            row.createCell(1).setCellValue("52");
        });

        var error = assertThrows(IllegalArgumentException.class, () -> numberRange(INVOICES, "1"));
        assertFalse(error.getMessage().contains("null"));
        assertTrue(error.getMessage().contains("No row"));
    }

    @Test
    @DisplayName("An empty tenant id is rejected before a number range is built")
    void should_reject_the_number_range_when_the_tenant_id_is_blank() {
        var error = assertThrows(IllegalArgumentException.class, () -> numberRange(INVOICES, null));
        assertEquals("MANDANT is empty", error.getMessage());
        assertEquals(
                "MANDANT is empty",
                assertThrows(IllegalArgumentException.class, () -> numberRange(INVOICES, " "))
                        .getMessage());
    }

    @Test
    @DisplayName("Two rows for one tenant and one range are still rejected")
    void should_reject_the_range_when_one_tenant_has_two_matching_rows() throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_NUMBER_RANGES);
            writeHeaders(sheet.createRow(0), MANDANT, PREFIX, BEZEICHNUNG);
            writeRange(sheet.createRow(1), "1", "52", INVOICES.deutsch());
            writeRange(sheet.createRow(2), "1", "99", INVOICES.deutsch());
        });

        var error = assertThrows(IllegalArgumentException.class, () -> numberRange(INVOICES, "1"));
        assertTrue(error.getMessage().contains("Multiple rows"));
    }

    @Test
    @DisplayName("A formula date uses the workbook 1904 window")
    void should_read_the_calendar_date_when_a_formula_uses_the_1904_window() throws Exception {
        var expected = LocalDate.of(2025, 2, 9);
        var serial = ChronoUnit.DAYS.between(LocalDate.of(1904, 1, 1), expected);
        useWorkbook(workbook -> {
            use1904Window(workbook);
            formulaDate(workbook, serial);
        });

        assertEquals("2025-02-09", invoiceData("1").get(RECHNUNGSDATUM));
    }

    @Test
    @DisplayName("A formula date keeps the calendar day in the 1900 window")
    void should_read_the_calendar_date_when_a_formula_uses_the_1900_window() throws Exception {
        useWorkbook(workbook -> formulaDate(workbook, "DATE(2025,2,9)"));
        assertEquals("2025-02-09", invoiceData("1").get(RECHNUNGSDATUM));
    }

    @Test
    @DisplayName("A formula error is a domain error instead of cell text")
    void should_reject_the_row_when_a_formula_cell_is_an_error() throws Exception {
        useWorkbook(workbook -> {
            var sheet = workbook.createSheet(SHEET_TENANTS);
            writeHeaders(sheet.createRow(0), MANDANT, FIRMA);
            var data = sheet.createRow(1);
            data.createCell(0).setCellValue("1");
            data.createCell(1).setCellFormula("#REF!");
            workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
        });

        var error = assertThrows(InvoiceException.class, () -> tenantData("1"));
        assertTrue(error.getMessage().contains("#REF!"));
    }

    @Test
    @DisplayName("A read error names the I/O failure when the path is not a workbook file")
    void should_describe_the_io_error_when_the_workbook_is_not_a_file() throws Exception {
        configuration().setProperty(BOOK_PATH, tempDir.toString());

        var error = assertThrows(IllegalStateException.class, () -> tenantData("1"));
        assertEquals("Could not read " + tempDir.toAbsolutePath().normalize(), error.getMessage());
        assertInstanceOf(IOException.class, error.getCause());
        assertFalse(error.getCause() instanceof NoSuchFileException);
    }

    @Test
    @DisplayName("A missing workbook still says the file was not found")
    void should_say_the_workbook_was_not_found_when_the_file_is_missing() throws Exception {
        var missing = tempDir.resolve("missing.xlsx");
        configuration().setProperty(BOOK_PATH, missing.toString());

        var error = assertThrows(IllegalStateException.class, () -> tenantData("1"));
        assertEquals(missing.toAbsolutePath().normalize() + " not found", error.getMessage());
        assertInstanceOf(NoSuchFileException.class, error.getCause());
    }

    @Test
    @DisplayName("A rewritten workbook is read again when only its size changes")
    void should_read_the_new_cell_when_the_file_size_changes() throws Exception {
        var path = tempDir.resolve("book.xlsx");
        var updated = "B".repeat(300);
        Files.write(path, tenantBook("Alpha"));
        configuration().setProperty(BOOK_PATH, path.toString());
        assertEquals("Alpha", tenantData("1").get(FIRMA));

        var modified = Files.getLastModifiedTime(path);
        var size = Files.size(path);
        Files.write(path, tenantBook(updated));
        Files.setLastModifiedTime(path, modified);

        assertEquals(modified, Files.getLastModifiedTime(path));
        assertTrue(Files.size(path) != size);
        assertEquals(updated, tenantData("1").get(FIRMA));
    }

    @Test
    @DisplayName("A rewritten workbook is read again when only its modified time changes")
    void should_read_the_new_cell_when_the_modified_time_changes() throws Exception {
        var pair = sameSizeTenantBooks();
        var path = tempDir.resolve("book.xlsx");
        Files.write(path, pair.firstBytes());
        configuration().setProperty(BOOK_PATH, path.toString());
        assertEquals(pair.firstName(), tenantData("1").get(FIRMA));

        var modified = Files.getLastModifiedTime(path);
        Files.write(path, pair.secondBytes());
        Files.setLastModifiedTime(path, FileTime.fromMillis(modified.toMillis() + 5_000));

        assertEquals(pair.firstBytes().length, Files.size(path));
        assertEquals(pair.secondName(), tenantData("1").get(FIRMA));
    }

    @Test
    @DisplayName("Formatted numbers stay intact when several sheets are read at once")
    void should_keep_formatted_values_when_sheets_are_read_together() throws Exception {
        var path = tempDir.resolve("book.xlsx");
        try (var workbook = new XSSFWorkbook()) {
            tenantSheet(workbook, "Acme", 12345, "00000");
            customerSheet(workbook, "Kunde GmbH", 23456, "0.00");
            var ranges = workbook.createSheet(SHEET_NUMBER_RANGES);
            writeHeaders(ranges.createRow(0), MANDANT, PREFIX, BEZEICHNUNG);
            writeRange(ranges.createRow(1), "1", "52", INVOICES.deutsch());
            try (var out = Files.newOutputStream(path)) {
                workbook.write(out);
            }
        }
        configuration().setProperty(BOOK_PATH, path.toString());

        var started = Files.getLastModifiedTime(path).toMillis();
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (var round = 0; round < 8; round++) {
                Files.setLastModifiedTime(
                        path, FileTime.fromMillis(started + (round + 1) * 1_000L));
                var gate = new CountDownLatch(1);
                var futures = new ArrayList<Future<Void>>();
                try {
                    futures.add(
                            pool.submit(() ->
                                    readAfter(
                                            gate,
                                            () -> {
                                                var tenant = tenantData("1");
                                                assertEquals("Acme", tenant.get(FIRMA));
                                                assertEquals("12345", tenant.get(PLZ));
                                            })));
                    futures.add(
                            pool.submit(() ->
                                    readAfter(
                                            gate,
                                            () -> {
                                                var customer = customerData("1");
                                                assertEquals("Kunde GmbH", customer.get(FIRMA1));
                                                assertEquals("23456.00", customer.get(PLZ));
                                            })));
                    futures.add(
                            pool.submit(() ->
                                    readAfter(
                                            gate,
                                            () ->
                                                    assertEquals(
                                                            "152", numberRange(INVOICES, "1")))));
                    futures.add(
                            pool.submit(() ->
                                    readAfter(
                                            gate,
                                            () ->
                                                    assertEquals(
                                                            "152", numberRange(INVOICES, "1")))));
                    gate.countDown();
                    for (var future : futures) {
                        future.get(15, TimeUnit.SECONDS);
                    }
                } catch (ExecutionException e) {
                    if (e.getCause() instanceof Error error) {
                        throw error;
                    }
                    throw e;
                } finally {
                    gate.countDown();
                }
            }
        }
    }

    private static Void readAfter(CountDownLatch gate, Runnable check) throws InterruptedException {
        gate.await();
        check.run();
        return null;
    }

    private void useWorkbook(Consumer<XSSFWorkbook> filler) throws Exception {
        var path = tempDir.resolve("book.xlsx");
        try (var workbook = new XSSFWorkbook()) {
            filler.accept(workbook);
            try (var out = Files.newOutputStream(path)) {
                workbook.write(out);
            }
        }
        configuration().setProperty(BOOK_PATH, path.toString());
    }

    private static void writeHeaders(Row row, String... titles) {
        for (var column = 0; column < titles.length; column++) {
            if (titles[column] != null) {
                row.createCell(column).setCellValue(titles[column]);
            }
        }
    }

    private static void writeRange(Row row, String tenantId, String prefix, String name) {
        row.createCell(0).setCellValue(tenantId);
        row.createCell(1).setCellValue(prefix);
        row.createCell(2).setCellValue(name);
    }

    private static void formulaDate(XSSFWorkbook workbook, long serial) {
        formulaDate(workbook, Long.toString(serial));
    }

    private static void formulaDate(XSSFWorkbook workbook, String formula) {
        var sheet = workbook.createSheet(SHEET_INVOICES);
        writeHeaders(sheet.createRow(0), RECHNUNGNR, RECHNUNGSDATUM);
        var data = sheet.createRow(1);
        data.createCell(0).setCellValue("1");
        var date = data.createCell(1);
        date.setCellFormula(formula);
        applyDateFormat(workbook, date);
        workbook.getCreationHelper().createFormulaEvaluator().evaluateAll();
    }

    private static void applyDateFormat(XSSFWorkbook workbook, Cell cell) {
        var style = workbook.createCellStyle();
        style.setDataFormat(
                workbook.getCreationHelper().createDataFormat().getFormat("yyyy-mm-dd"));
        cell.setCellStyle(style);
    }

    private static void use1904Window(XSSFWorkbook workbook) {
        var properties =
                workbook.getCTWorkbook().isSetWorkbookPr()
                        ? workbook.getCTWorkbook().getWorkbookPr()
                        : workbook.getCTWorkbook().addNewWorkbookPr();
        properties.setDate1904(true);
    }

    private static byte[] tenantBook(String firma) throws IOException {
        try (var workbook = new XSSFWorkbook();
                var out = new ByteArrayOutputStream()) {
            tenantSheet(workbook, firma, 12345, "0");
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static void tenantSheet(
            XSSFWorkbook workbook, String firma, double postcode, String format) {
        var sheet = workbook.createSheet(SHEET_TENANTS);
        writeHeaders(sheet.createRow(0), MANDANT, FIRMA, PLZ);
        var row = sheet.createRow(1);
        row.createCell(0).setCellValue("1");
        row.createCell(1).setCellValue(firma);
        setNumber(workbook, row.createCell(2), postcode, format);
    }

    private static void customerSheet(
            XSSFWorkbook workbook, String firma, double postcode, String format) {
        var sheet = workbook.createSheet(SHEET_CUSTOMERS);
        writeHeaders(sheet.createRow(0), KUNDENR, FIRMA1, PLZ);
        var row = sheet.createRow(1);
        row.createCell(0).setCellValue("1");
        row.createCell(1).setCellValue(firma);
        setNumber(workbook, row.createCell(2), postcode, format);
    }

    private static void setNumber(XSSFWorkbook workbook, Cell cell, double value, String format) {
        cell.setCellValue(value);
        var style = workbook.createCellStyle();
        style.setDataFormat(workbook.createDataFormat().getFormat(format));
        cell.setCellStyle(style);
    }

    private static BookPair sameSizeTenantBooks() throws IOException {
        var bySize = new LinkedHashMap<Integer, BookBytes>();
        for (var count = 0; count < 80; count++) {
            var name = "N" + count;
            var bytes = tenantBook(name);
            var previous = bySize.putIfAbsent(bytes.length, new BookBytes(name, bytes));
            if (previous != null) {
                return new BookPair(previous.name(), previous.bytes(), name, bytes);
            }
        }
        throw new AssertionError("no two tenant workbooks shared a file size");
    }

    private static Properties configuration() throws Exception {
        var field = Configuration.class.getDeclaredField("PROPERTIES");
        field.setAccessible(true);
        return (Properties) field.get(null);
    }

    private record BookBytes(String name, byte[] bytes) {}

    private record BookPair(
            String firstName, byte[] firstBytes, String secondName, byte[] secondBytes) {}
}
