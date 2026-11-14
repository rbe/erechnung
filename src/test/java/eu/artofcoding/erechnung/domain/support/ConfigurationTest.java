package eu.artofcoding.erechnung.domain.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurationTest {

    @Test
    @DisplayName("the Excel book path is the workbook from erechnung.properties")
    void should_read_the_workbook_when_the_book_path_is_loaded() {
        assertEquals(Path.of("src/test/resources/Book.xlsx"), Configuration.bookPath());
        assertTrue(Files.isRegularFile(Configuration.bookPath()));
    }

    @Test
    @DisplayName("the outbound invoice directory comes from erechnung.properties")
    void should_read_the_invoice_directory_when_the_outbound_path_is_loaded() {
        assertEquals(Path.of("src/test/resources/invoice-pdfs"), Configuration.outboundInvoicePath());
    }

    @Test
    @DisplayName("a working-directory properties file overrides only the keys it sets")
    void should_prefer_the_working_directory_when_both_property_files_set_a_path(@TempDir Path tempDir)
            throws Exception {
        var user = tempDir.resolve("erechnung.properties");
        Files.writeString(user, "erechnung.book.path=/data/other.xlsx\n");
        try (var classpath = Configuration.class.getResourceAsStream("/erechnung.properties")) {
            var merged = Configuration.merge(classpath, user);
            assertEquals("/data/other.xlsx", merged.getProperty("erechnung.book.path"));
            assertEquals("src/test/resources/invoice-pdfs", merged.getProperty("erechnung.outboundInvoice.path"));
        }
    }

    @Test
    @DisplayName("a missing classpath file still accepts the working-directory file")
    void should_read_the_working_directory_when_the_classpath_file_is_missing(@TempDir Path tempDir)
            throws Exception {
        var user = tempDir.resolve("erechnung.properties");
        Files.writeString(user, "erechnung.book.path=book.xlsx\n");
        var merged = Configuration.merge(null, user);
        assertEquals("book.xlsx", merged.getProperty("erechnung.book.path"));
    }

    @Test
    @DisplayName("an unreadable working-directory properties file fails with its path")
    void should_fail_when_the_working_directory_properties_file_cannot_be_read(@TempDir Path tempDir)
            throws Exception {
        var user = tempDir.resolve("erechnung.properties");
        Files.createDirectory(user);
        var error = assertThrows(IllegalStateException.class, () -> Configuration.merge(null, user));
        assertTrue(error.getMessage().contains(user.toAbsolutePath().toString()));
    }

}
