package eu.artofcoding.erechnung.domain.support;

// id: ADR-0005

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class IOUtilsTest {

    @Test
    @DisplayName("an existing extension is replaced")
    void should_replace_extension_when_file_has_extension() {
        Path input = Path.of("test.pdf");
        Path expected = Path.of("test.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("an extension is added to a file without one")
    void should_add_extension_when_file_has_no_extension() {
        Path input = Path.of("test");
        Path expected = Path.of("test.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("only the last extension is replaced")
    void should_replace_last_extension_when_file_name_has_multiple_dots() {
        Path input = Path.of("test.tar.gz");
        Path expected = Path.of("test.tar.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("the directory is kept when the extension changes")
    void should_keep_directory_when_extension_is_changed() {
        Path input = Path.of("some/dir/test.pdf");
        Path expected = Path.of("some/dir/test.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("a hidden file gets the extension appended")
    void should_append_extension_when_file_is_hidden() {
        Path input = Path.of(".gitignore");
        Path expected = Path.of(".gitignore.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("a dotfile keeps its name when the extension is added")
    void should_keep_dotfile_name_when_extension_is_added() {
        assertEquals(
                Path.of(".gitignore.xml"), IOUtils.changeExtension(Path.of(".gitignore"), "xml"));
    }

    @Test
    @DisplayName("a path with no file name is rejected")
    void should_reject_when_path_has_no_file_name() {
        var error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> IOUtils.changeExtension(Path.of("/"), "xml"));

        assertTrue(error.getMessage().contains("no file name"));
        assertThrows(
                IllegalArgumentException.class, () -> IOUtils.changeExtension(Path.of("."), "xml"));
    }

    @Test
    @DisplayName("builds the ZUGFeRD PDF name from the visual invoice PDF")
    void should_build_a_zugferd_pdf_name_when_the_visual_pdf_extension_changes() {
        var input = Path.of("invoices/152567.pdf");
        assertEquals(
                Path.of("invoices/152567.zugferd.pdf"),
                IOUtils.changeExtension(input, "zugferd.pdf"));
    }

    @Test
    @DisplayName("builds the extract XML name from a ZUGFeRD PDF")
    void should_build_a_zugferd_xml_name_when_extracting_from_a_zugferd_pdf() {
        var input = Path.of("invoices/152567.zugferd.pdf");
        assertEquals(
                Path.of("invoices/152567.zugferd.zugferd.xml"),
                IOUtils.changeExtension(input, "zugferd.xml"));
    }

    @Test
    @DisplayName("builds the XML name used when an outbound invoice is exported")
    void should_build_an_xml_name_when_the_zugferd_pdf_extension_changes_to_xml() {
        var input = Path.of("invoices/152567.zugferd.pdf");
        assertEquals(Path.of("invoices/152567.zugferd.xml"), IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("builds the PDF/A sibling name when no target path is given")
    void should_build_a_pdfa_name_when_no_target_path_is_given() {
        var input = Path.of("invoices/input.pdf");
        assertEquals(
                Path.of("invoices/input.pdfa.pdf"), IOUtils.changeExtension(input, "pdfa.pdf"));
    }
}
