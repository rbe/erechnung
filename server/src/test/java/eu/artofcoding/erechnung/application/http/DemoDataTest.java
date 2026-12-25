package eu.artofcoding.erechnung.application.http;

// id: ADR-0010

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.application.http.DemoFolder.NotADemoFolderException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceJson;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import eu.artofcoding.erechnung.domain.zugferd.ZugferdValidation;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoDataTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 3, 2);

  @TempDir Path demo;

  private Path invoices;

  private InvoiceNumberStore numbers;

  @BeforeEach
  void writeDemoData() throws Exception {
    DemoData.write(demo, TODAY);
    var dataFolder = demo.resolve("orgme/erechnung");
    invoices = dataFolder.resolve("invoices");
    numbers = new InvoiceNumberStore(DataFolder.of(dataFolder, null));
  }

  @Test
  @DisplayName("gives sent invoices, drafts, and a gap for two tenants")
  void should_have_sent_invoices_drafts_and_a_gap() throws Exception {
    assertEquals(
        List.of("1010001 sent", "1010002 sent", "1010004", "1010005", "2010001"), givenNumbers());
  }

  @Test
  @DisplayName("stores an invoice JSON for each number, and a valid ZUGFeRD PDF for the sent ones")
  void should_store_the_files_that_orgme_reads() throws Exception {
    for (var range : numbers.ranges()) {
      for (var number : range.issued()) {
        var invoice = InvoiceJson.read(numbers.invoiceJson(number));
        assertEquals(number.toString(), invoice.invoiceNumber());
        assertFalse(invoice.issueDate().isAfter(TODAY));
        assertEquals(range.isSent(number), Files.exists(pdf(number)));
      }
    }
    ZugferdValidation.assertValid(invoices.resolve("1010001.pdf"));
    ZugferdValidation.assertValid(invoices.resolve("1010002.pdf"));
  }

  @Test
  @DisplayName("has two VAT rates, a small business, and more lines than one page holds")
  void should_cover_the_special_cases() {
    var twoRates = InvoiceJson.read(invoices.resolve("1010001.json"));
    assertEquals(new BigDecimal("533.00"), twoRates.totals().gross());
    assertEquals(40, InvoiceJson.read(invoices.resolve("1010005.json")).lines().size());
    var smallBusiness = InvoiceJson.read(invoices.resolve("2010001.json"));
    assertTrue(smallBusiness.seller().smallBusiness());
    assertEquals(new BigDecimal("0.00"), smallBusiness.totals().tax());
  }

  @Test
  @DisplayName("has one file to check with the XML and one without it")
  void should_write_the_files_to_check() {
    var toImport = demo.resolve("to-import/erechnung");
    ZugferdValidation.assertValid(toImport.resolve("rechnung-TB-117.pdf"));
    var withoutXml = toImport.resolve("rechnung-ohne-zugferd.pdf");
    assertTrue(PdfUtils.isPdfA3(withoutXml));
    assertThrows(RuntimeException.class, () -> ZugferdValidation.assertValid(withoutXml));
  }

  @Test
  @DisplayName("a second run removes the changes and keeps the files of other programs")
  void should_replace_only_its_own_folder() throws Exception {
    var journal = Files.writeString(demo.resolve("orgme/journal.md"), "OrgMe");
    var added = Files.writeString(invoices.resolve("added.txt"), "added");
    DemoData.write(demo, TODAY);
    assertTrue(Files.exists(journal));
    assertFalse(Files.exists(added));
    assertEquals(5, givenNumbers().size());
  }

  @Test
  @DisplayName("a folder with files and no marker stays unchanged")
  void should_refuse_a_folder_of_the_owner() throws Exception {
    Files.delete(demo.resolve(DemoFolder.MARKER_FILE));
    var own = Files.writeString(invoices.resolve("own.txt"), "mine");
    assertThrows(NotADemoFolderException.class, () -> DemoData.write(demo, TODAY));
    assertEquals("mine", Files.readString(own));
  }

  private Path pdf(InvoiceNumber number) {
    return invoices.resolve(number + ".pdf");
  }

  private List<String> givenNumbers() throws Exception {
    var given = new ArrayList<String>();
    for (var range : numbers.ranges()) {
      for (var number : range.issued()) {
        given.add(number + (range.isSent(number) ? " sent" : ""));
      }
    }
    return given;
  }
}
