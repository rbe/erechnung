package eu.artofcoding.erechnung.application;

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
    @DisplayName("A plain PDF is converted to PDF/A-3B")
    void should_convert_plain_pdf_to_pdfa3b() throws Exception {
        Path nonPdfA = Path.of("server/src/test/resources/EmptyPDF.pdf");
        assertTrue(Files.exists(nonPdfA));
        assertFalse(PdfUtils.isPdfA3(nonPdfA));

        Path target = tempDir.resolve("target-pdfa.pdf");
        PdfUtils.convertToPdfA(nonPdfA, target);
        assertTrue(Files.exists(target));
        assertTrue(PdfUtils.isPdfA3(target));

        Path ensuredAgain = PdfUtils.ensurePdfA(target);
        assertEquals(target, ensuredAgain);
    }

}
