package eu.artofcoding.erechnung.domain.support;

// id: ADR-0002
// id: ADR-0004

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.xmpbox.xml.DomXmpParser;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.verapdf.pdfa.results.TestAssertion;
import org.verapdf.pdfa.validation.profiles.RuleId;

class PdfUtilsTest {

  private static final String KEYWORDS = "Rechnung, ZUGFeRD";

  private static final byte[] PREVIOUS_TARGET = "previous-output".getBytes();

  @TempDir Path tempDir;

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

  @Test
  @DisplayName("leaves an existing target unchanged when PDF/A validation fails")
  void should_leave_the_existing_target_unchanged_when_validation_fails() throws Exception {
    var source = pdfWithUnembeddedFont("unembedded.pdf");
    var target = tempDir.resolve("existing.pdf");
    Files.write(target, PREVIOUS_TARGET);

    var error =
        assertThrows(IllegalStateException.class, () -> PdfUtils.convertToPdfA(source, target));

    assertTrue(error.getMessage().startsWith("PDF is not PDF/A-3B"));
    assertArrayEquals(PREVIOUS_TARGET, Files.readAllBytes(target));
    assertEquals(Set.of("unembedded.pdf", "existing.pdf"), fileNames(tempDir));
  }

  @Test
  @DisplayName("does not create the target when PDF/A validation fails")
  void should_not_create_the_target_when_validation_fails() throws Exception {
    var source = pdfWithUnembeddedFont("unembedded.pdf");
    var target = tempDir.resolve("missing.pdf");

    var error =
        assertThrows(IllegalStateException.class, () -> PdfUtils.convertToPdfA(source, target));

    assertTrue(error.getMessage().startsWith("PDF is not PDF/A-3B"));
    assertFalse(Files.exists(target));
    assertEquals(Set.of("unembedded.pdf"), fileNames(tempDir));
  }

  @Test
  @DisplayName("keeps the original bytes when in-place validation fails")
  void should_keep_the_original_bytes_when_in_place_validation_fails() throws Exception {
    var source = pdfWithUnembeddedFont("invoice.pdf");
    var original = Files.readAllBytes(source);

    var error =
        assertThrows(IllegalStateException.class, () -> PdfUtils.convertToPdfA(source, source));

    assertTrue(error.getMessage().startsWith("PDF is not PDF/A-3B"));
    assertArrayEquals(original, Files.readAllBytes(source));
    assertEquals(Set.of("invoice.pdf"), fileNames(tempDir));
  }

  @Test
  @DisplayName("keeps pdf:Keywords when the document info has Keywords")
  void should_keep_pdf_keywords_when_document_info_has_keywords() throws Exception {
    var source = tempDir.resolve("keywords.pdf");
    var target = tempDir.resolve("keywords-pdfa.pdf");
    try (var doc = Loader.loadPDF(Path.of("server/src/test/resources/EmptyPDF.pdf").toFile())) {
      doc.getDocumentInformation().setKeywords(KEYWORDS);
      doc.save(source.toFile());
    }
    assertEquals(KEYWORDS, documentKeywords(source));
    assertNull(xmpKeywords(source));

    PdfUtils.convertToPdfA(source, target);

    assertEquals(KEYWORDS, documentKeywords(target));
    assertEquals(KEYWORDS, xmpKeywords(target));
    assertTrue(PdfUtils.isPdfA3(target));
  }

  @Test
  @DisplayName("converts a PDF onto its own path")
  void should_write_pdfa3b_when_source_and_target_are_the_same_path() throws Exception {
    var pdf = tempDir.resolve("same.pdf");
    Files.copy(Path.of("server/src/test/resources/EmptyPDF.pdf"), pdf);

    PdfUtils.convertToPdfA(pdf, pdf);

    assertTrue(Files.isRegularFile(pdf));
    assertTrue(PdfUtils.isPdfA3(pdf));
    assertEquals(Set.of("same.pdf"), fileNames(tempDir));
  }

  @Test
  @DisplayName("logs the broken rules of PDF/A-3B before the conversion")
  void should_log_the_broken_rules_when_a_plain_pdf_is_converted() throws Exception {
    var plain = tempDir.resolve("plain.pdf");
    Files.copy(Path.of("server/src/test/resources/EmptyPDF.pdf"), plain);

    var log = logOfEnsurePdfA(plain);

    var reason =
        log.indexOf(
            "plain.pdf is converted to PDF/A-3B, because it breaks these rules of PDF/A 3b");
    assertTrue(reason >= 0, log);
    assertTrue(reason < log.indexOf("Wrote PDF/A-3B"), log);
    var rules = log.lines().filter(line -> line.matches("\\d+(\\.\\d+)+ .+")).toList();
    assertFalse(rules.isEmpty(), log);
  }

  @Test
  @DisplayName("names a rule once when several objects break it")
  void should_name_a_rule_once_when_several_objects_break_it() {
    var text = PdfUtils.brokenRules(List.of(failed("6.1"), failed("6.2"), failed("6.1")));

    assertEquals(List.of("6.1 broken", "6.2 broken"), text.lines().toList());
  }

  @Test
  @DisplayName("names 20 rules and says that more are left out when 21 are broken")
  void should_leave_out_rules_when_more_than_twenty_are_broken() {
    var failures = IntStream.rangeClosed(1, 21).mapToObj(rule -> failed("6." + rule)).toList();

    var twenty = PdfUtils.brokenRules(failures.subList(0, 20)).lines().toList();
    var more = PdfUtils.brokenRules(failures).lines().toList();

    assertEquals(20, twenty.size());
    assertEquals("6.20 broken", twenty.getLast());
    assertEquals(twenty, more.subList(0, 20));
    assertEquals(List.of("Further PDF/A failures omitted"), more.subList(20, more.size()));
  }

  @Test
  @DisplayName("logs no reason when the PDF is already PDF/A-3")
  void should_log_no_reason_when_the_pdf_is_already_pdfa3() {
    var pdfA = tempDir.resolve("pdfa.pdf");
    PdfUtils.convertToPdfA(Path.of("server/src/test/resources/EmptyPDF.pdf"), pdfA);

    var log = logOfEnsurePdfA(pdfA);

    assertTrue(log.contains("is already"), log);
    assertFalse(log.contains("is converted"), log);
  }

  @Test
  @DisplayName("logs the PDF/A version when a valid PDF/A-2 file is converted")
  void should_log_the_version_when_a_pdfa2_file_is_converted() throws Exception {
    var log = logOfEnsurePdfA(pdfA2());

    assertTrue(log.contains("is converted to PDF/A-3B, because it is PDF/A 2b"), log);
  }

  @Test
  @DisplayName("logs that veraPDF could not read a file that is no PDF")
  void should_log_that_the_file_is_unreadable_when_it_is_no_pdf() throws Exception {
    var noPdf = Files.writeString(tempDir.resolve("no.pdf"), "not a pdf");

    var log =
        logOf(() -> assertThrows(IllegalStateException.class, () -> PdfUtils.ensurePdfA(noPdf)));

    assertTrue(log.contains("because veraPDF could not read it"), log);
  }

  private static TestAssertion failed(String clause) {
    var rule = mock(RuleId.class);
    when(rule.getClause()).thenReturn(clause);
    var assertion = mock(TestAssertion.class);
    when(assertion.getStatus()).thenReturn(TestAssertion.Status.FAILED);
    when(assertion.getRuleId()).thenReturn(rule);
    when(assertion.getMessage()).thenReturn("broken");
    return assertion;
  }

  /** slf4j-simple writes to the System.err of the moment, so the test reads the log there. */
  private static String logOf(Runnable action) {
    var previous = System.err;
    var log = new ByteArrayOutputStream();
    try (var stream = new PrintStream(log, true, StandardCharsets.UTF_8)) {
      System.setErr(stream);
      action.run();
    } finally {
      System.setErr(previous);
    }
    return log.toString(StandardCharsets.UTF_8);
  }

  private static String logOfEnsurePdfA(Path pdf) {
    return logOf(() -> {
      var pdfA = PdfUtils.ensurePdfA(pdf);
      if (!pdfA.equals(pdf)) {
        pdfA.toFile().delete();
      }
    });
  }

  /** A PDF/A-3B file without attachments is also valid PDF/A-2B when its metadata says so. */
  private Path pdfA2() throws IOException {
    var pdfA3 = tempDir.resolve("pdfa3.pdf");
    var pdfA2 = tempDir.resolve("pdfa2.pdf");
    PdfUtils.convertToPdfA(Path.of("server/src/test/resources/EmptyPDF.pdf"), pdfA3);
    try (var doc = Loader.loadPDF(pdfA3.toFile())) {
      var metadata = doc.getDocumentCatalog().getMetadata();
      var xmp = new String(metadata.toByteArray(), StandardCharsets.UTF_8);
      var part2 = xmp.replace("<pdfaid:part>3<", "<pdfaid:part>2<");
      metadata.importXMPMetadata(part2.getBytes(StandardCharsets.UTF_8));
      doc.save(pdfA2.toFile());
    }
    return pdfA2;
  }

  private Path pdfWithUnembeddedFont(String name) throws IOException {
    var path = tempDir.resolve(name);
    try (var doc = new PDDocument()) {
      var page = new PDPage();
      doc.addPage(page);
      try (var contents = new PDPageContentStream(doc, page)) {
        contents.beginText();
        contents.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
        contents.newLineAtOffset(72, 720);
        contents.showText("Not embedded");
        contents.endText();
      }
      doc.save(path.toFile());
    }
    return path;
  }

  private static String documentKeywords(Path pdf) throws IOException {
    try (var doc = Loader.loadPDF(pdf.toFile())) {
      return doc.getDocumentInformation().getKeywords();
    }
  }

  private static String xmpKeywords(Path pdf) throws Exception {
    try (var doc = Loader.loadPDF(pdf.toFile())) {
      var metadata = doc.getDocumentCatalog().getMetadata();
      if (metadata == null) {
        return null;
      }
      try (var xmp = metadata.exportXMPMetadata()) {
        var schema = new DomXmpParser().parse(xmp).getAdobePDFSchema();
        return schema == null ? null : schema.getKeywords();
      }
    }
  }

  private static Set<String> fileNames(Path directory) throws IOException {
    try (var paths = Files.list(directory)) {
      return paths.map(path -> path.getFileName().toString()).collect(Collectors.toSet());
    }
  }
}
