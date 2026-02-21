package eu.artofcoding.erechnung.application;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class PdfUtilsTest {

    @TempDir
    Path tempDir;

    @Test
    void testIsPdfA_and_Conversion() throws Exception {
        // Use the provided non-PDF/A file
        Path nonPdfA = Path.of("src/test/resources/EmptyPDF.pdf");
        assertTrue(Files.exists(nonPdfA), "EmptyPDF.pdf should exist");

        assertFalse(PdfUtils.isPdfA(nonPdfA), "EmptyPDF.pdf should not be PDF/A compliant");

        // Convert using ensurePdfA
        Path pdfA = PdfUtils.ensurePdfA(nonPdfA);
        assertTrue(Files.exists(pdfA));
        assertTrue(PdfUtils.isPdfA(pdfA), "Converted PDF should be PDF/A compliant");
        assertNotEquals(nonPdfA, pdfA, "ensurePdfA should return a new path (temp file) for non-compliant input");

        // Convert to specific target
        Path target = tempDir.resolve("target-pdfa.pdf");
        PdfUtils.convertToPdfA(nonPdfA, target);
        assertTrue(Files.exists(target));
        assertTrue(PdfUtils.isPdfA(target), "Converted target PDF should be PDF/A compliant");

        // Check ensurePdfA on already compliant file
        Path ensuredAgain = PdfUtils.ensurePdfA(target);
        assertEquals(target, ensuredAgain, "ensurePdfA should return original path if already compliant");
    }

}
