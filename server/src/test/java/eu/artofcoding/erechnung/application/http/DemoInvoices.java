package eu.artofcoding.erechnung.application.http;

import eu.artofcoding.erechnung.domain.invoice.Buyer;
import eu.artofcoding.erechnung.domain.invoice.InvoiceLine;
import eu.artofcoding.erechnung.domain.invoice.Seller;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * The invented invoices of the demo data. Alex Muster, the person of the demo data of OrgMe, takes
 * photos as a side job. The sellers, the numbers, and the first amount also stand in {@code
 * server/src/demo} of rbe/finanzdesk and must stay equal. No name, account, or tax number here
 * belongs to a real person or company.
 */
final class DemoInvoices {

  /** What the owner did with an invoice after it got its number. */
  enum State {
    SENT,
    DRAFT,
    DELETED
  }

  /** One invoice. Its number is the next one of {@code tenant} in range 1. */
  record DemoInvoice(
      int tenant,
      State state,
      int daysAgo,
      int daysToPay,
      Seller seller,
      Buyer buyer,
      List<InvoiceLine> lines) {}

  static final int RANGE = 1;

  private static final Seller PHOTOGRAPHER =
      new Seller(
          "Alex Muster Fotografie",
          "Lindenhof 12",
          "12345",
          "Musterstadt",
          "DE",
          "Alex Muster",
          "11/111/11111",
          "DE999999999",
          "DE00500000000000000001",
          "MUSTDEFFXXX",
          false);

  private static final Seller COURSES =
      new Seller(
          "Alex Muster Fotokurse",
          "Lindenhof 12",
          "12345",
          "Musterstadt",
          "DE",
          "Alex Muster",
          "11/111/22222",
          "",
          "DE00500000000000000001",
          "MUSTDEFFXXX",
          true);

  private static final Seller CARPENTER =
      new Seller(
          "Tischlerei Berger",
          "Werkstraße 7",
          "12345",
          "Musterstadt",
          "DE",
          "Tom Berger",
          "22/222/22222",
          "DE888888888",
          "DE00500000000000000117",
          "MUSTDEFFXXX",
          false);

  private static final Buyer CARPENTER_AS_BUYER =
      buyer("K-001", "Tischlerei Berger", "Werkstraße 7", "Tom Berger", "tom@berger.example.com");

  private static final Buyer TAX_ADVISER =
      buyer(
          "K-002",
          "Steuerberatung Wolff",
          "Marktplatz 3",
          "Petra Wolff",
          "petra@wolff.example.com");

  private static final Buyer COURSE_CLUB =
      buyer("K-003", "Kursverein Musterstadt", "Schulweg 1", "", "kurse@verein.example.com");

  private static final Buyer ALEX =
      buyer("K-117", "Alex Muster", "Lindenhof 12", "Alex Muster", "alex@example.com");

  /** In the order in which they get their numbers, so the deleted one leaves a gap. */
  static final List<DemoInvoice> INVOICES =
      List.of(
          new DemoInvoice(
              1,
              State.SENT,
              62,
              14,
              PHOTOGRAPHER,
              CARPENTER_AS_BUYER,
              List.of(
                  line("4", "Produktfotos", "Küchenfronten, je Stunde", "85.00", "19"),
                  line("1", "Nutzungsrechte", "Web und Druck, zwei Jahre", "120.00", "7"))),
          new DemoInvoice(
              1,
              State.SENT,
              25,
              14,
              PHOTOGRAPHER,
              TAX_ADVISER,
              List.of(
                  line("2.5", "Porträts im Büro", "Team mit fünf Personen", "95.00", "19"),
                  line("5", "Bildbearbeitung", "je Bild", "18.50", "19"))),
          new DemoInvoice(
              1,
              State.DELETED,
              12,
              14,
              PHOTOGRAPHER,
              TAX_ADVISER,
              List.of(line("1", "Doppelt angelegt", "", "95.00", "19"))),
          new DemoInvoice(
              1,
              State.DRAFT,
              2,
              14,
              PHOTOGRAPHER,
              CARPENTER_AS_BUYER,
              List.of(
                  line("6", "Fotos der neuen Küche", "nach dem Einbau", "85.00", "19"),
                  line("1", "Anfahrt", "pauschal", "35.00", "19"))),
          new DemoInvoice(1, State.DRAFT, 0, 30, PHOTOGRAPHER, TAX_ADVISER, linesForTwoPages()),
          new DemoInvoice(
              2,
              State.DRAFT,
              5,
              14,
              COURSES,
              COURSE_CLUB,
              List.of(line("1", "Fotokurs für Anfänger", "ein Nachmittag", "60.00", "0"))));

  /** The bill for the kitchen of Alex, which is also a mail in the demo data of rbe/emailtodisk. */
  static final DemoInvoice RECEIVED =
      new DemoInvoice(
          1,
          State.SENT,
          26,
          35,
          CARPENTER,
          ALEX,
          List.of(line("1", "Einbau der Küche", "Material und Montage", "2000.00", "19")));

  static final String RECEIVED_NUMBER = "TB-117";

  private DemoInvoices() {}

  private static Buyer buyer(String id, String name, String address, String contact, String email) {
    return new Buyer(id, name, address, "12345", "Musterstadt", "DE", contact, email);
  }

  private static InvoiceLine line(
      String quantity, String name, String description, String unitPrice, String vatPercent) {
    return new InvoiceLine(
        new BigDecimal(quantity),
        name,
        description,
        new BigDecimal(unitPrice),
        new BigDecimal(vatPercent));
  }

  private static List<InvoiceLine> linesForTwoPages() {
    var lines = new ArrayList<InvoiceLine>();
    for (var picture = 1; picture <= 40; picture++) {
      lines.add(
          line(
              "1",
              "Bild " + picture,
              "Archivbild, Größe M, mit Zeichen äöüß € „Zitat“ <b>&</b>",
              "12.90",
              "19"));
    }
    return lines;
  }
}
