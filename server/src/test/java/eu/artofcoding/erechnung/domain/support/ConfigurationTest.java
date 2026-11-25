package eu.artofcoding.erechnung.domain.support;

// id: ADR-0003

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigurationTest {

    @TempDir Path temp;

    @Test
    @DisplayName("the Excel book path is the workbook from erechnung.properties")
    void should_read_the_workbook_when_the_book_path_is_loaded() {
        assertEquals(Path.of("server/src/test/resources/Book.xlsx"), Configuration.bookPath());
        assertTrue(Files.isRegularFile(Configuration.bookPath()));
    }

    @Test
    @DisplayName("the outbound invoice directory comes from erechnung.properties")
    void should_read_the_invoice_directory_when_the_outbound_path_is_loaded() {
        assertEquals(
                Path.of("server/src/test/resources/invoice-pdfs"),
                Configuration.outboundInvoicePath());
    }

    @Test
    @DisplayName("a missing classpath file is not an error when the working-directory file exists")
    void should_not_log_error_when_classpath_file_is_missing_and_user_file_exists()
            throws Exception {
        var user = temp.resolve("erechnung.properties");
        Files.writeString(user, "erechnung.book.path=book.xlsx\n");
        var properties = new Properties();
        var err = new ByteArrayOutputStream();
        var previous = System.err;
        System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
        try {
            Configuration.loadInto(properties, null, user);
        } finally {
            System.setErr(previous);
        }

        assertEquals("book.xlsx", properties.getProperty("erechnung.book.path"));
        assertFalse(
                err.toString(StandardCharsets.UTF_8).contains("ERROR"),
                err.toString(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("the working-directory file overrides the classpath file")
    void should_override_classpath_properties_when_user_file_is_present() throws Exception {
        var user = temp.resolve("erechnung.properties");
        Files.writeString(user, "erechnung.book.path=from-user\n");
        var classpath =
                new ByteArrayInputStream(
                        "erechnung.book.path=from-classpath\nerechnung.outboundInvoice.path=pdfs\n"
                                .getBytes(StandardCharsets.UTF_8));
        var properties = new Properties();

        Configuration.loadInto(properties, classpath, user);

        assertEquals("from-user", properties.getProperty("erechnung.book.path"));
        assertEquals("pdfs", properties.getProperty("erechnung.outboundInvoice.path"));
    }

    @Test
    @DisplayName("the classpath default documents the working-directory override and sets no paths")
    void should_ship_classpath_defaults_when_the_working_directory_file_overrides_them()
            throws Exception {
        var text = Files.readString(Path.of("server/src/main/resources/erechnung.properties"));

        assertTrue(text.contains("working directory"));
        assertTrue(text.lines().noneMatch(line -> line.startsWith("erechnung.")));
    }
}
