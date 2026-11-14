package eu.artofcoding.erechnung.domain.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfUtilsTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("a plain PDF is written as PDF/A-3B")
    void should_write_pdfa3b_when_a_plain_pdf_is_converted() throws Exception {
        Path source = Path.of("src/test/resources/EmptyPDF.pdf");
        assertTrue(Files.exists(source));
        assertFalse(PdfUtils.isPdfA3(source));

        Path target = tempDir.resolve("target-pdfa.pdf");
        PdfUtils.convertToPdfA(source, target);
        assertTrue(PdfUtils.isPdfA3(target));
    }

    @Test
    @DisplayName("an existing PDF/A-3 file is left in place")
    void should_return_the_same_file_when_the_pdf_is_already_pdfa3() throws Exception {
        Path source = Path.of("src/test/resources/EmptyPDF.pdf");
        Path target = tempDir.resolve("already-pdfa.pdf");
        PdfUtils.convertToPdfA(source, target);

        assertEquals(target, PdfUtils.ensurePdfA(target));
    }

}
