package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Fills {@code ${placeholder}} tokens in a LibreOffice Writer template. The template is a zip
 * archive; only {@code content.xml}, {@code styles.xml}, and {@code meta.xml} are changed. The
 * {@code mimetype} entry stays stored and uncompressed, which is what Writer expects.
 */
public final class OdtTemplateFiller {

    private static final String LINE_PLACEHOLDER_PREFIX = "${line.";

    private static final String LINE_ROW_ERROR =
            "Writer template line placeholders must sit in a single table:table-row";

    private static final String ROW_TAG = "table:table-row";

    private OdtTemplateFiller() {
        throw new AssertionError();
    }

    /**
     * Writes a copy of {@code template} with this invoice's {@code ${...}} tokens filled in. Each
     * token is replaced from the original template text, so a value that contains {@code ${...}}
     * stays as text. Every {@code line.*} token must sit in one {@code table:table-row}; that row
     * is repeated for each invoice line.
     *
     * @param template ODT Writer template to read
     * @param invoice values that replace the tokens
     * @param target filled template; may be the same file as {@code template}
     */
    public static void fill(Path template, InvoiceDescription invoice, Path target) {
        if (template == null || !Files.isRegularFile(template)) {
            throw new InvoiceException("Writer template not found: " + template);
        }
        if (invoice == null) {
            throw new InvoiceException("Invoice description is required");
        }
        if (target == null) {
            throw new InvoiceException("Filled template path is required");
        }
        var sawContent = false;
        byte[] filled;
        try {
            // The target may be the template. Finish the archive in memory so the
            // source is not truncated before it has been read.
            var source = Files.readAllBytes(template);
            var buffer = new ByteArrayOutputStream();
            try (var zis = new ZipInputStream(new ByteArrayInputStream(source));
                    var zos = new ZipOutputStream(buffer)) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    var data = zis.readAllBytes();
                    var stored =
                            "mimetype".equals(entry.getName())
                                    || entry.getMethod() == ZipEntry.STORED;
                    if (isTemplateXml(entry.getName())) {
                        if ("content.xml".equals(entry.getName())) {
                            sawContent = true;
                        }
                        var text = new String(data, StandardCharsets.UTF_8);
                        text = fillPlaceholders(text, invoice);
                        data = text.getBytes(StandardCharsets.UTF_8);
                        stored = false;
                    }
                    writeEntry(zos, entry.getName(), data, stored);
                }
            }
            filled = buffer.toByteArray();
        } catch (ZipException e) {
            throw new InvoiceException("Writer template is not a valid ODT file: " + template, e);
        } catch (IOException e) {
            throw new InvoiceException("Could not fill Writer template " + template, e);
        }
        if (!sawContent) {
            throw new InvoiceException("Writer template has no content.xml: " + template);
        }
        try {
            var parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.write(target, filled);
        } catch (IOException e) {
            throw new InvoiceException("Could not fill Writer template " + template, e);
        }
    }

    private static boolean isTemplateXml(String name) {
        return "content.xml".equals(name) || "styles.xml".equals(name) || "meta.xml".equals(name);
    }

    private static String fillPlaceholders(String xml, InvoiceDescription invoice) {
        var lineRow = singleLineRow(xml);
        var scalars = invoice.fields();
        if (lineRow == null) {
            return apply(xml, scalars);
        }
        var filled = new StringBuilder(xml.length());
        filled.append(apply(xml.substring(0, lineRow.start()), scalars));
        var row = xml.substring(lineRow.start(), lineRow.end());
        for (var line : invoice.lineFields()) {
            var values = new LinkedHashMap<String, String>(scalars);
            values.putAll(line);
            filled.append(apply(row, values));
        }
        filled.append(apply(xml.substring(lineRow.end()), scalars));
        return filled.toString();
    }

    /**
     * The one row whose own text contains every {@code ${line.*}} token. Tokens in two rows, or
     * outside a row, are rejected. Nested rows stay distinct so an inner row does not count as the
     * outer row.
     */
    private static RowSpan singleLineRow(String xml) {
        var rows = tableRows(xml);
        RowSpan lineRow = null;
        var from = 0;
        while (from < xml.length()) {
            var found = xml.indexOf(LINE_PLACEHOLDER_PREFIX, from);
            if (found < 0) {
                return lineRow;
            }
            var owner = innermostRow(rows, found);
            if (owner == null || (lineRow != null && !owner.equals(lineRow))) {
                throw new InvoiceException(LINE_ROW_ERROR);
            }
            lineRow = owner;
            from = found + LINE_PLACEHOLDER_PREFIX.length();
        }
        return lineRow;
    }

    /**
     * Match {@code table:table-row} elements by nesting depth. A non-greedy match would end the
     * outer row at the first nested closing tag.
     */
    private static List<RowSpan> tableRows(String xml) {
        var rows = new ArrayList<RowSpan>();
        var open = new ArrayDeque<Integer>();
        var index = 0;
        while (index < xml.length()) {
            var lt = xml.indexOf('<', index);
            if (lt < 0) {
                break;
            }
            if (xml.startsWith("<!--", lt)) {
                var end = xml.indexOf("-->", lt + 4);
                index = end < 0 ? xml.length() : end + 3;
                continue;
            }
            if (xml.startsWith("<![CDATA[", lt)) {
                var end = xml.indexOf("]]>", lt + 9);
                index = end < 0 ? xml.length() : end + 3;
                continue;
            }
            var closeEnd = rowCloseEnd(xml, lt);
            if (closeEnd >= 0) {
                if (!open.isEmpty()) {
                    rows.add(new RowSpan(open.pop(), closeEnd));
                }
                index = closeEnd;
                continue;
            }
            if (isRowOpen(xml, lt)) {
                var gt = endOfTag(xml, lt);
                if (gt < 0) {
                    break;
                }
                if (!selfClosing(xml, lt, gt)) {
                    open.push(lt);
                }
                index = gt + 1;
                continue;
            }
            index = lt + 1;
        }
        return rows;
    }

    private static boolean isRowOpen(String xml, int lt) {
        var prefix = "<" + ROW_TAG;
        if (!xml.startsWith(prefix, lt) || lt + prefix.length() >= xml.length()) {
            return false;
        }
        var next = xml.charAt(lt + prefix.length());
        return next == '>' || next == '/' || Character.isWhitespace(next);
    }

    private static int rowCloseEnd(String xml, int lt) {
        var prefix = "</" + ROW_TAG;
        if (!xml.startsWith(prefix, lt)) {
            return -1;
        }
        var index = lt + prefix.length();
        while (index < xml.length() && Character.isWhitespace(xml.charAt(index))) {
            index++;
        }
        if (index < xml.length() && xml.charAt(index) == '>') {
            return index + 1;
        }
        return -1;
    }

    private static int endOfTag(String xml, int lt) {
        var quote = '\0';
        for (var i = lt + 1; i < xml.length(); i++) {
            var c = xml.charAt(i);
            if (quote != '\0') {
                if (c == quote) {
                    quote = '\0';
                }
                continue;
            }
            if (c == '"' || c == '\'') {
                quote = c;
                continue;
            }
            if (c == '>') {
                return i;
            }
        }
        return -1;
    }

    private static boolean selfClosing(String xml, int lt, int gt) {
        var index = gt - 1;
        while (index > lt && Character.isWhitespace(xml.charAt(index))) {
            index--;
        }
        return index > lt && xml.charAt(index) == '/';
    }

    private static RowSpan innermostRow(List<RowSpan> rows, int index) {
        RowSpan best = null;
        for (var row : rows) {
            if (row.start() <= index
                    && index < row.end()
                    && (best == null || row.start() > best.start())) {
                best = row;
            }
        }
        return best;
    }

    /**
     * Replaces each known token in {@code xml} once. Text taken from a value is not scanned again,
     * so a value cannot expand another placeholder.
     */
    private static String apply(String xml, Map<String, String> values) {
        rejectUnknownLinePlaceholders(xml, values);
        var filled = new StringBuilder(xml.length());
        var cursor = 0;
        while (cursor < xml.length()) {
            var start = xml.indexOf("${", cursor);
            if (start < 0) {
                filled.append(xml, cursor, xml.length());
                break;
            }
            var end = xml.indexOf('}', start + 2);
            if (end < 0) {
                filled.append(xml, cursor, xml.length());
                break;
            }
            filled.append(xml, cursor, start);
            var key = xml.substring(start + 2, end);
            if (values.containsKey(key)) {
                filled.append(escapeXml(values.get(key)));
            } else {
                filled.append(xml, start, end + 1);
            }
            cursor = end + 1;
        }
        return filled.toString();
    }

    private static void rejectUnknownLinePlaceholders(String xml, Map<String, String> values) {
        var from = 0;
        while (from < xml.length()) {
            var found = xml.indexOf(LINE_PLACEHOLDER_PREFIX, from);
            if (found < 0) {
                return;
            }
            var end = xml.indexOf('}', found + LINE_PLACEHOLDER_PREFIX.length());
            if (end < 0) {
                throw new InvoiceException(LINE_ROW_ERROR);
            }
            var key = xml.substring(found + 2, end);
            if (!values.containsKey(key)) {
                throw new InvoiceException(LINE_ROW_ERROR);
            }
            from = end + 1;
        }
    }

    private static String escapeXml(String value) {
        var escaped = new StringBuilder(value.length());
        var index = 0;
        while (index < value.length()) {
            var codePoint = value.codePointAt(index);
            if (!isXmlChar(codePoint)) {
                throw new InvoiceException(
                        "Invoice text contains a character that is not allowed in XML: U+%04X"
                                .formatted(codePoint));
            }
            switch (codePoint) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&apos;");
                default -> escaped.appendCodePoint(codePoint);
            }
            index += Character.charCount(codePoint);
        }
        return escaped.toString();
    }

    /**
     * XML 1.0 Char production. Tab, newline, and carriage return are allowed; the other C0 controls
     * are not.
     */
    private static boolean isXmlChar(int codePoint) {
        return codePoint == 0x9
                || codePoint == 0xA
                || codePoint == 0xD
                || (codePoint >= 0x20 && codePoint <= 0xD7FF)
                || (codePoint >= 0xE000 && codePoint <= 0xFFFD)
                || (codePoint >= 0x10000 && codePoint <= 0x10FFFF);
    }

    private static void writeEntry(ZipOutputStream zos, String name, byte[] data, boolean stored)
            throws IOException {
        var out = new ZipEntry(name);
        if (stored) {
            out.setMethod(ZipEntry.STORED);
            out.setSize(data.length);
            out.setCrc(crc(data));
        }
        zos.putNextEntry(out);
        zos.write(data);
        zos.closeEntry();
    }

    private static long crc(byte[] data) {
        var crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    private record RowSpan(int start, int end) {}
}
