package eu.artofcoding.erechnung.domain.numbering;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * The given numbers of one tenant and number range: the last running number, the sent ones, and the
 * deleted ones (docs/adr/ADR-0011.md rules 2 to 4). The value has no I/O and does not change; each
 * operation returns a new value.
 */
public final class NumberRange {

    private final NumberRangeKey key;

    private final long last;

    private final SortedSet<Long> sent;

    private final SortedSet<Long> deleted;

    private NumberRange(
            NumberRangeKey key, long last, Collection<Long> sent, Collection<Long> deleted) {
        if (last < 0) {
            throw new InvoiceNumberException("The last running number cannot be negative.");
        }
        this.key = key;
        this.last = last;
        this.sent = new TreeSet<>(sent);
        this.deleted = new TreeSet<>(deleted);
    }

    /** A range that has given no number. */
    public static NumberRange empty(NumberRangeKey key) {
        return new NumberRange(key, 0, List.of(), List.of());
    }

    /** A range as it was stored. */
    public static NumberRange of(
            NumberRangeKey key, long last, Collection<Long> sent, Collection<Long> deleted) {
        return new NumberRange(key, last, sent, deleted);
    }

    public NumberRangeKey key() {
        return key;
    }

    public long last() {
        return last;
    }

    public List<Long> sent() {
        return List.copyOf(sent);
    }

    public List<Long> deleted() {
        return List.copyOf(deleted);
    }

    /** The given numbers that were not deleted, in order (docs/adr/ADR-0011.md rule 9). */
    public List<InvoiceNumber> issued() {
        var numbers = new ArrayList<InvoiceNumber>();
        for (var running = 1L; running <= last; running++) {
            if (!deleted.contains(running)) {
                numbers.add(new InvoiceNumber(key.tenant(), key.range(), running));
            }
        }
        return numbers;
    }

    /** Whether {@code number} of this range carries the sent mark. */
    public boolean isSent(InvoiceNumber number) {
        return number.key().equals(key) && sent.contains(number.running());
    }

    /** The number that {@link #issue()} gives. */
    public InvoiceNumber next() {
        return new InvoiceNumber(key.tenant(), key.range(), last + 1);
    }

    /** The range after it gave {@link #next()}. */
    public NumberRange issue() {
        return new NumberRange(key, last + 1, sent, deleted);
    }

    /** The range with the sent mark of {@code number}. A second mark changes nothing. */
    public NumberRange markSent(InvoiceNumber number) {
        var running = given(number);
        var marked = new TreeSet<>(sent);
        marked.add(running);
        return new NumberRange(key, last, marked, deleted);
    }

    /**
     * The range without {@code number}. When it is the last number, it and each deleted number
     * directly before it are free again. Otherwise it stays a gap.
     */
    public NumberRange delete(InvoiceNumber number) {
        var running = given(number);
        if (sent.contains(running)) {
            throw new SentInvoiceNumberException(number);
        }
        var gaps = new TreeSet<>(deleted);
        gaps.add(running);
        var newLast = last;
        while (newLast > 0 && gaps.contains(newLast)) {
            gaps.remove(newLast);
            newLast--;
        }
        return new NumberRange(key, newLast, sent, gaps);
    }

    private long given(InvoiceNumber number) {
        if (!number.key().equals(key)
                || number.running() > last
                || deleted.contains(number.running())) {
            throw new UnknownInvoiceNumberException(number);
        }
        return number.running();
    }
}
