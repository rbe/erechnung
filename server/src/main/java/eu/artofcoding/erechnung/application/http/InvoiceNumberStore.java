package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import eu.artofcoding.erechnung.domain.numbering.NumberRange;
import eu.artofcoding.erechnung.domain.numbering.NumberRangeKey;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the state of each tenant and number range in {@code .invoice-numbers/<M><NN>.json} of the
 * data folder (docs/adr/ADR-0011.md rule 5). One lock serialises every change.
 */
final class InvoiceNumberStore {

  static final String STATE_FOLDER = ".invoice-numbers";

  static final String INVOICE_FOLDER = "invoices";

  private static final Logger LOGGER = LoggerFactory.getLogger(InvoiceNumberStore.class);

  private static final Pattern STATE_FILE = Pattern.compile("([1-9][0-9]{2})\\.json");

  private final Path root;

  private final ReentrantLock lock = new ReentrantLock();

  InvoiceNumberStore(DataFolder folder) {
    this.root = folder.root();
  }

  /** Gives the next number of {@code key}. */
  InvoiceNumber issue(NumberRangeKey key) throws IOException {
    InvoiceNumber given;
    lock.lock();
    try {
      var range = read(key);
      given = range.next();
      write(range.issue());
    } finally {
      lock.unlock();
    }
    LOGGER.info("Gave invoice number {}", given);
    return given;
  }

  /** Stores the sent mark of {@code number}. */
  void markSent(InvoiceNumber number) throws IOException {
    lock.lock();
    try {
      write(read(number.key()).markSent(number));
    } finally {
      lock.unlock();
    }
    LOGGER.info("Marked invoice {} as sent", number);
  }

  /**
   * Deletes the invoice JSON and the PDFs of {@code number} and frees the number when it is the
   * last.
   */
  void delete(InvoiceNumber number) throws IOException {
    lock.lock();
    try {
      var range = read(number.key()).delete(number);
      Files.deleteIfExists(invoiceJson(number));
      // The number can be given again. A PDF that stays would then show the deleted invoice.
      Files.deleteIfExists(invoicePdf(number));
      Files.deleteIfExists(visualPdf(number));
      write(range);
    } finally {
      lock.unlock();
    }
    LOGGER.info("Deleted invoice {}", number);
  }

  /** Every tenant and range that gave a number, ordered by tenant and range (rule 9). */
  List<NumberRange> ranges() throws IOException {
    var folder = root.resolve(STATE_FOLDER);
    if (!Files.isDirectory(folder)) {
      return List.of();
    }
    var keys = new ArrayList<NumberRangeKey>();
    try (var files = Files.list(folder)) {
      files
          .map(file -> STATE_FILE.matcher(file.getFileName().toString()))
          .filter(Matcher::matches)
          .forEach(name -> keys.add(rangeKey(name.group(1))));
    }
    keys.sort(Comparator.comparing(NumberRangeKey::toString));
    var ranges = new ArrayList<NumberRange>();
    lock.lock();
    try {
      for (var key : keys) {
        ranges.add(read(key));
      }
    } finally {
      lock.unlock();
    }
    return ranges;
  }

  /** The numbers of {@code key}, which can have given none. */
  NumberRange range(NumberRangeKey key) throws IOException {
    lock.lock();
    try {
      return read(key);
    } finally {
      lock.unlock();
    }
  }

  /** The invoice JSON of {@code number} (docs/adr/ADR-0011.md rule 7). */
  Path invoiceJson(InvoiceNumber number) {
    return root.resolve(INVOICE_FOLDER).resolve(number + ".json");
  }

  /** The PDF of {@code number} that the caller of the XML route wrote (rbe/finanzdesk). */
  Path invoicePdf(InvoiceNumber number) {
    return root.resolve(INVOICE_FOLDER).resolve(number + ".pdf");
  }

  /** The PDF of {@code number} before the XML was added, as rbe/finanzdesk names it. */
  Path visualPdf(InvoiceNumber number) {
    return root.resolve(INVOICE_FOLDER).resolve(number + ".odisee.pdf");
  }

  private NumberRange read(NumberRangeKey key) throws IOException {
    var file = stateFile(key);
    // Only a missing file means that no number was given. A damaged one must not start again.
    if (Files.notExists(file)) {
      return NumberRange.empty(key);
    }
    JsonNode state;
    try {
      state = Replies.MAPPER.readTree(file.toFile());
    } catch (JsonProcessingException e) {
      throw damaged(key, e);
    }
    var last = state.path("last");
    if (!last.isIntegralNumber() || !last.canConvertToLong() || last.asLong() < 0) {
      throw damaged(key, null);
    }
    return NumberRange.of(
        key,
        last.asLong(),
        runningNumbers(key, state.path("sent"), last.asLong()),
        runningNumbers(key, state.path("deleted"), last.asLong()));
  }

  private static IOException damaged(NumberRangeKey key, Exception cause) {
    return new IOException(
        "The number state %s/%s.json is damaged. Restore it before a number is given."
            .formatted(STATE_FOLDER, key),
        cause);
  }

  private void write(NumberRange range) throws IOException {
    var file = stateFile(range.key());
    Files.createDirectories(file.getParent());
    var state = Replies.MAPPER.createObjectNode().put("last", range.last());
    var sent = state.putArray("sent");
    range.sent().forEach(sent::add);
    var deleted = state.putArray("deleted");
    range.deleted().forEach(deleted::add);
    var staging = Files.createTempFile(file.getParent(), ".state-", ".part");
    try {
      Replies.MAPPER.writeValue(staging.toFile(), state);
      // Without this a power loss after the move can leave an empty state file.
      try (var channel = FileChannel.open(staging, StandardOpenOption.WRITE)) {
        channel.force(true);
      }
      Files.move(
          staging, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } finally {
      Files.deleteIfExists(staging);
    }
  }

  private Path stateFile(NumberRangeKey key) {
    return root.resolve(STATE_FOLDER).resolve(key + ".json");
  }

  private static NumberRangeKey rangeKey(String prefix) {
    return new NumberRangeKey(prefix.charAt(0) - '0', Integer.parseInt(prefix.substring(1)));
  }

  private static List<Long> runningNumbers(NumberRangeKey key, JsonNode array, long last)
      throws IOException {
    if (!array.isArray()) {
      throw damaged(key, null);
    }
    var numbers = new ArrayList<Long>();
    for (var node : array) {
      if (!node.isIntegralNumber()
          || !node.canConvertToLong()
          || node.asLong() < 1
          || node.asLong() > last) {
        throw damaged(key, null);
      }
      numbers.add(node.asLong());
    }
    return numbers;
  }
}
