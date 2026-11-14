package eu.artofcoding.erechnung.domain.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IOUtilsTest {

    @Test
    @DisplayName("replaces the extension when the file name already has one")
    void should_replace_the_extension_when_the_file_name_has_one() {
        assertEquals(Path.of("test.xml"), IOUtils.changeExtension(Path.of("test.pdf"), "xml"));
    }

    @Test
    @DisplayName("appends the extension when the file name has no dot")
    void should_append_the_extension_when_the_file_name_has_none() {
        assertEquals(Path.of("test.xml"), IOUtils.changeExtension(Path.of("test"), "xml"));
    }

    @Test
    @DisplayName("replaces only the last segment when the name has several dots")
    void should_replace_only_the_last_segment_when_the_name_has_several_dots() {
        assertEquals(Path.of("test.tar.xml"), IOUtils.changeExtension(Path.of("test.tar.gz"), "xml"));
    }

    @Test
    @DisplayName("keeps the parent directory when the extension changes")
    void should_keep_the_parent_directory_when_the_extension_changes() {
        assertEquals(Path.of("some/dir/test.xml"), IOUtils.changeExtension(Path.of("some/dir/test.pdf"), "xml"));
    }

    @Test
    @DisplayName("treats a leading dot as the separator when the name is hidden")
    void should_treat_a_leading_dot_as_the_separator_when_the_name_is_hidden() {
        assertEquals(Path.of(".xml"), IOUtils.changeExtension(Path.of(".gitignore"), "xml"));
    }

    @Test
    @DisplayName("keeps only the new extension when the name is a single dot")
    void should_keep_only_the_new_extension_when_the_name_is_a_single_dot() {
        assertEquals(Path.of(".xml"), IOUtils.changeExtension(Path.of("."), "xml"));
    }

    @Test
    @DisplayName("builds the ZUGFeRD PDF name from the visual invoice PDF")
    void should_build_a_zugferd_pdf_name_when_the_visual_pdf_extension_changes() {
        var input = Path.of("invoices/152567.pdf");
        assertEquals(Path.of("invoices/152567.zugferd.pdf"), IOUtils.changeExtension(input, "zugferd.pdf"));
    }

    @Test
    @DisplayName("builds the extract XML name from a ZUGFeRD PDF")
    void should_build_a_zugferd_xml_name_when_extracting_from_a_zugferd_pdf() {
        var input = Path.of("invoices/152567.zugferd.pdf");
        assertEquals(Path.of("invoices/152567.zugferd.zugferd.xml"), IOUtils.changeExtension(input, "zugferd.xml"));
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
        assertEquals(Path.of("invoices/input.pdfa.pdf"), IOUtils.changeExtension(input, "pdfa.pdf"));
    }

}
