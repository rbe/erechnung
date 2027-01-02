package eu.artofcoding.erechnung.application;

// id: ADR-0002

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import eu.artofcoding.erechnung.domain.support.Configuration;
import eu.artofcoding.erechnung.domain.support.PdfUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

class CreateAndCheckCommandTest {

  private static final Path RESOURCES = Path.of("server/src/test/resources");

  @TempDir Path dataFolder;

  @Test
  @DisplayName("the check command accepts the invoice that the create command made of a plain PDF")
  void should_pass_the_check_when_the_invoice_is_created_from_a_plain_pdf() throws Exception {
    var visual = invoiceFolder().resolve("152567.pdf");
    assertFalse(PdfUtils.isPdfA3(visual));

    assertEquals(0, run("-p", "-t", "1", "-c", "1", "-i", "567"));

    var created = dataFolder.resolve("invoices/152567.zugferd.pdf");
    assertTrue(PdfUtils.isPdfA3(created));
    assertEquals(0, run("-k", created.toString()));
    assertEquals(1, run("-k", visual.toString()));
  }

  private Path invoiceFolder() throws IOException {
    var invoices = Files.createDirectory(dataFolder.resolve("invoices"));
    Files.copy(RESOURCES.resolve("Book.xlsx"), dataFolder.resolve("Book.xlsx"));
    Files.copy(RESOURCES.resolve("invoice-pdfs/152567.pdf"), invoices.resolve("152567.pdf"));
    Files.writeString(
        dataFolder.resolve("erechnung.properties"),
        "erechnung.book.path=Book.xlsx\nerechnung.outboundInvoice.path=invoices\n");
    Configuration.useDataFolder(dataFolder);
    return invoices;
  }

  private static int run(String... arguments) {
    return new CommandLine(new Main()).execute(arguments);
  }
}
