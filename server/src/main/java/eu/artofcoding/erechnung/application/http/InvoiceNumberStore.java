package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import eu.artofcoding.erechnung.domain.numbering.NumberRange;
import eu.artofcoding.erechnung.domain.numbering.NumberRangeKey;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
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

    /** Deletes the invoice JSON of {@code number} and frees the number when it is the last. */
    void delete(InvoiceNumber number) throws IOException {
        lock.lock();
        try {
            var range = read(number.key()).delete(number);
            Files.deleteIfExists(invoiceJson(number));
            write(range);
        } finally {
            lock.unlock();
        }
        LOGGER.info("Deleted invoice {}", number);
    }

    /** The invoice JSON of {@code number} (docs/adr/ADR-0011.md rule 7). */
    Path invoiceJson(InvoiceNumber number) {
        return root.resolve(INVOICE_FOLDER).resolve(number + ".json");
    }

    private NumberRange read(NumberRangeKey key) throws IOException {
        var file = stateFile(key);
        if (!Files.isRegularFile(file)) {
            return NumberRange.empty(key);
        }
        var state = Replies.MAPPER.readTree(file.toFile());
        return NumberRange.of(
                key,
                state.path("last").asLong(),
                runningNumbers(state.path("sent")),
                runningNumbers(state.path("deleted")));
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
            Files.move(
                    staging,
                    file,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    private Path stateFile(NumberRangeKey key) {
        return root.resolve(STATE_FOLDER).resolve(key + ".json");
    }

    private static List<Long> runningNumbers(JsonNode array) {
        var numbers = new ArrayList<Long>();
        array.forEach(node -> numbers.add(node.asLong()));
        return numbers;
    }
}
