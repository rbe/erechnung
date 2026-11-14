package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.invoice.InvoiceDescription;
import eu.artofcoding.erechnung.domain.invoice.TemplateFields;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Fills {@code ${placeholder}} tokens in a LibreOffice Writer template.
 * The template is a zip archive; only {@code content.xml}, {@code styles.xml},
 * and {@code meta.xml} are changed. The {@code mimetype} entry stays stored
 * and uncompressed, which is what Writer expects.
 */
public final class OdtTemplateFiller {

    private static final Pattern TABLE_ROW = Pattern.compile(
            "<table:table-row\\b[^>]*>.*?</table:table-row>", Pattern.DOTALL);

    private static final String LINE_PLACEHOLDER_PREFIX = "${line.";

    private OdtTemplateFiller() {
        throw new AssertionError();
    }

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
        try {
            var parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (var zis = new ZipInputStream(Files.newInputStream(template));
                 var zos = new ZipOutputStream(Files.newOutputStream(target))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    var data = zis.readAllBytes();
                    var stored = "mimetype".equals(entry.getName()) || entry.getMethod() == ZipEntry.STORED;
                    if (isTemplateXml(entry.getName())) {
                        if ("content.xml".equals(entry.getName())) {
                            sawContent = true;
                        }
                        var text = new String(data, StandardCharsets.UTF_8);
                        text = expandLineRows(text, invoice);
                        text = apply(text, invoice.fields());
                        data = text.getBytes(StandardCharsets.UTF_8);
                        stored = false;
                    }
                    writeEntry(zos, entry.getName(), data, stored);
                }
            }
        } catch (ZipException e) {
            throw new InvoiceException("Writer template is not a valid ODT file: " + template, e);
        } catch (IOException e) {
            throw new InvoiceException("Could not fill Writer template " + template, e);
        }
        if (!sawContent) {
            throw new InvoiceException("Writer template has no content.xml: " + template);
        }
    }

    private static boolean isTemplateXml(String name) {
        return "content.xml".equals(name) || "styles.xml".equals(name) || "meta.xml".equals(name);
    }

    private static String expandLineRows(String xml, InvoiceDescription invoice) {
        var matcher = TABLE_ROW.matcher(xml);
        var filled = new StringBuilder();
        while (matcher.find()) {
            var row = matcher.group();
            if (!row.contains(LINE_PLACEHOLDER_PREFIX)) {
                continue;
            }
            var expanded = new StringBuilder();
            for (var line : invoice.lineFields()) {
                expanded.append(apply(row, line));
            }
            matcher.appendReplacement(filled, java.util.regex.Matcher.quoteReplacement(expanded.toString()));
        }
        matcher.appendTail(filled);
        var result = filled.toString();
        if (result.contains(LINE_PLACEHOLDER_PREFIX)) {
            throw new InvoiceException(
                    "Writer template line placeholders must sit in a single table:table-row");
        }
        return result;
    }

    private static String apply(String xml, Map<String, String> values) {
        var result = xml;
        for (var entry : values.entrySet()) {
            result = result.replace(TemplateFields.placeholder(entry.getKey()), escapeXml(entry.getValue()));
        }
        return result;
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static void writeEntry(ZipOutputStream zos, String name, byte[] data, boolean stored) throws IOException {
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

}
