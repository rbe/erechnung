package eu.artofcoding.erechnung.application.http;

import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/**
 * Draws a demo invoice as plain lines of text on one page. The demo data needs a PDF for a sent
 * invoice, and rbe/odisee26, which makes the PDF of a real one, does not run then.
 */
final class DemoInvoicePdf {

  private static final String FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

  private static final float LEFT = 60;

  private static final float TOP = 780;

  private static final float FONT_SIZE = 10;

  private static final float LEADING = 16;

  private DemoInvoicePdf() {}

  /** Writes the invoice as PDF/A-3, without the ZUGFeRD XML. */
  static void write(InvoiceDescription invoice, Path target) throws IOException {
    var plain = Files.createTempFile("erechnung-demo-", ".pdf");
    try {
      draw(textLines(invoice), plain);
      PdfUtils.convertToPdfA(plain, target);
    } finally {
      Files.deleteIfExists(plain);
    }
  }

  private static List<String> textLines(InvoiceDescription invoice) {
    var seller = invoice.seller();
    var buyer = invoice.buyer();
    var text = new ArrayList<String>();
    text.add(seller.name());
    text.add(seller.address() + ", " + seller.zip() + " " + seller.city());
    text.add("");
    text.add(buyer.name());
    text.add(buyer.address());
    text.add(buyer.zip() + " " + buyer.city());
    text.add("");
    text.add("Rechnung " + invoice.invoiceNumber() + " vom " + invoice.issueDate());
    text.add("");
    for (var line : invoice.lines()) {
      text.add(
          "%s x %s (%s), %s %% USt: %s EUR"
              .formatted(
                  line.quantity().toPlainString(),
                  line.name(),
                  line.description(),
                  line.vatPercent().toPlainString(),
                  line.netAmount().toPlainString()));
    }
    text.add("");
    text.add("Netto " + invoice.totals().net().toPlainString() + " EUR");
    text.add("Umsatzsteuer " + invoice.totals().tax().toPlainString() + " EUR");
    text.add("Brutto " + invoice.totals().gross().toPlainString() + " EUR");
    text.add("");
    text.add("Zahlbar bis " + invoice.dueDate() + " auf das Konto " + seller.iban());
    text.add("Testdaten. Diese Rechnung ist erfunden.");
    return text;
  }

  private static void draw(List<String> text, Path target) throws IOException {
    try (var document = new PDDocument();
        var font = PDDocument.class.getResourceAsStream(FONT)) {
      var page = new PDPage(PDRectangle.A4);
      document.addPage(page);
      drawPage(document, page, PDType0Font.load(document, font), text);
      document.save(target.toFile());
    }
  }

  private static void drawPage(PDDocument document, PDPage page, PDFont font, List<String> text)
      throws IOException {
    try (var content = new PDPageContentStream(document, page)) {
      content.beginText();
      content.setFont(font, FONT_SIZE);
      content.setLeading(LEADING);
      content.newLineAtOffset(LEFT, TOP);
      for (var line : text) {
        content.showText(line);
        content.newLine();
      }
      content.endText();
    }
  }
}
