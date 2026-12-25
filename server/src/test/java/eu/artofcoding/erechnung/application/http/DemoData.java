package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.node.ObjectNode;
import eu.artofcoding.erechnung.application.TemplateInvoiceService;
import eu.artofcoding.erechnung.application.http.DemoFolder.NotADemoFolderException;
import eu.artofcoding.erechnung.application.http.DemoInvoices.DemoInvoice;
import eu.artofcoding.erechnung.application.http.DemoInvoices.State;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import eu.artofcoding.erechnung.domain.numbering.NumberRangeKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

/**
 * Writes the invented invoices into the demo folder of OrgMe, through the code that serves them
 * (docs/adr/ADR-0010.md rule 9). {@code make demo-data} runs it.
 */
public final class DemoData {

  private static final TemplateInvoiceService EMBEDDER =
      new TemplateInvoiceService((odt, pdf) -> {
        throw new IllegalStateException("The demo data converts no template.");
      });

  private final Path root;

  private final InvoiceNumberStore numbers;

  private final LocalDate today;

  private DemoData(Path dataFolder, LocalDate today) throws IOException {
    this.root = dataFolder;
    this.numbers = new InvoiceNumberStore(DataFolder.of(dataFolder, null));
    this.today = today;
  }

  public static void main(String[] arguments) throws IOException {
    if (arguments.length != 1) {
      System.err.println("demo-data: the folder is missing.");
      System.exit(2);
    }
    try {
      write(Path.of(arguments[0]), LocalDate.now());
      System.out.println("demo-data: erechnung has sent invoices, drafts, and two files to check.");
    } catch (NotADemoFolderException refused) {
      System.err.println("demo-data: " + refused.getMessage());
      System.exit(1);
    }
  }

  /** Writes the invoices with dates before {@code today}, and the files to upload and check. */
  static void write(Path demo, LocalDate today) throws IOException {
    var folder = DemoFolder.prepare(demo);
    var data = new DemoData(folder.dataFolder(), today);
    for (var invoice : DemoInvoices.INVOICES) {
      data.writeInvoice(invoice);
    }
    data.deleteInvoices();
    data.writeReceivedInvoice(folder.toImport());
  }

  /** Does what OrgMe does for a new invoice: takes the next number and stores the invoice JSON. */
  private void writeInvoice(DemoInvoice invoice) throws IOException {
    var number = numbers.issue(new NumberRangeKey(invoice.tenant(), DemoInvoices.RANGE));
    var description = describe(invoice, number.toString());
    var json = numbers.invoiceJson(number);
    Files.createDirectories(json.getParent());
    writeJson(description, json);
    if (invoice.state() == State.SENT) {
      writeZugferdPdf(description, json, json.resolveSibling(number + ".odisee.pdf"));
      numbers.markSent(number);
    }
  }

  /** A number that is deleted after the next one was given stays a gap. */
  private void deleteInvoices() throws IOException {
    for (var range : numbers.ranges()) {
      var ofTenant =
          DemoInvoices.INVOICES.stream().filter(i -> i.tenant() == range.key().tenant()).toList();
      for (var number : range.issued()) {
        if (ofTenant.get((int) number.running() - 1).state() == State.DELETED) {
          numbers.delete(number);
        }
      }
    }
  }

  private void writeReceivedInvoice(Path toImport) throws IOException {
    var description = describe(DemoInvoices.RECEIVED, DemoInvoices.RECEIVED_NUMBER);
    var json = Files.createTempFile("erechnung-demo-", ".json");
    try {
      writeJson(description, json);
      var visual = toImport.resolve("rechnung-ohne-zugferd.pdf");
      DemoInvoicePdf.write(description, visual);
      EMBEDDER.embedValidatedZugferdXml(
          json, visual, toImport.resolve("rechnung-" + DemoInvoices.RECEIVED_NUMBER + ".pdf"));
    } finally {
      Files.deleteIfExists(json);
    }
  }

  private static void writeZugferdPdf(InvoiceDescription description, Path json, Path visual)
      throws IOException {
    DemoInvoicePdf.write(description, visual);
    EMBEDDER.embedValidatedZugferdXml(
        json, visual, json.resolveSibling(description.invoiceNumber() + ".pdf"));
  }

  private InvoiceDescription describe(DemoInvoice invoice, String number) {
    var issued = today.minusDays(invoice.daysAgo());
    return new InvoiceDescription(
        number,
        issued,
        issued.minusDays(7),
        issued,
        issued.plusDays(invoice.daysToPay()),
        "EUR",
        invoice.seller(),
        invoice.buyer(),
        invoice.lines(),
        null);
  }

  /** The invoice JSON as OrgMe writes it. */
  private static void writeJson(InvoiceDescription description, Path target) throws IOException {
    var json = Replies.MAPPER.createObjectNode();
    json.put("invoiceNumber", description.invoiceNumber());
    json.put("issueDate", description.issueDate().toString());
    json.put("deliveryPeriodStart", description.deliveryPeriodStart().toString());
    json.put("deliveryPeriodEnd", description.deliveryPeriodEnd().toString());
    json.put("dueDate", description.dueDate().toString());
    json.put("currency", description.currency());
    ObjectNode seller = Replies.MAPPER.valueToTree(description.seller());
    if (description.seller().vatId() == null) {
      seller.put("vatId", "");
    }
    json.set("seller", seller);
    json.set("buyer", Replies.MAPPER.valueToTree(description.buyer()));
    json.set("lines", Replies.MAPPER.valueToTree(description.lines()));
    json.set("totals", Replies.MAPPER.valueToTree(description.totals()));
    Replies.MAPPER.writerWithDefaultPrettyPrinter().writeValue(target.toFile(), json);
  }
}
