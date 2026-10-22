package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.invoice.TemplateFields;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Minimal Writer template used by tests and as the shape of {@code examples/invoice-template.odt}.
 */
public final class SampleOdt {

    private SampleOdt() {
        throw new AssertionError();
    }

    public static void write(Path target) throws IOException {
        write(target, defaultContent());
    }

    public static void write(Path target, String contentXml) throws IOException {
        var parent = target.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (var zos = new ZipOutputStream(Files.newOutputStream(target))) {
            var mimetype = "application/vnd.oasis.opendocument.text".getBytes(StandardCharsets.US_ASCII);
            var stored = new ZipEntry("mimetype");
            stored.setMethod(ZipEntry.STORED);
            stored.setSize(mimetype.length);
            stored.setCrc(crc(mimetype));
            zos.putNextEntry(stored);
            zos.write(mimetype);
            zos.closeEntry();
            writeDeflated(zos, "content.xml", contentXml);
            writeDeflated(zos, "styles.xml", styles());
            writeDeflated(zos, "meta.xml", meta());
            writeDeflated(zos, "META-INF/manifest.xml", manifest());
        }
    }

    public static String defaultContent() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" office:version="1.3">
                  <office:body>
                    <office:text>
                      <text:p>Invoice %s</text:p>
                      <text:p>%s</text:p>
                      <text:p>%s %s %s</text:p>
                      <text:p>%s</text:p>
                      <text:p>%s %s</text:p>
                      <text:p>%s %s</text:p>
                      <table:table table:name="Lines">
                        <table:table-column/>
                        <table:table-row>
                          <table:table-cell>
                            <text:p>%s</text:p>
                          </table:table-cell>
                          <table:table-cell>
                            <text:p>%s</text:p>
                          </table:table-cell>
                          <table:table-cell>
                            <text:p>%s</text:p>
                          </table:table-cell>
                        </table:table-row>
                      </table:table>
                      <text:p>%s %s %s</text:p>
                    </office:text>
                  </office:body>
                </office:document-content>
                """.formatted(
                TemplateFields.placeholder(TemplateFields.INVOICE_NUMBER),
                TemplateFields.placeholder(TemplateFields.SELLER_NAME),
                TemplateFields.placeholder(TemplateFields.SELLER_ZIP),
                TemplateFields.placeholder(TemplateFields.SELLER_CITY),
                TemplateFields.placeholder(TemplateFields.SELLER_IBAN),
                TemplateFields.placeholder(TemplateFields.BUYER_NAME),
                TemplateFields.placeholder(TemplateFields.ISSUE_DATE),
                TemplateFields.placeholder(TemplateFields.DUE_DATE),
                TemplateFields.placeholder(TemplateFields.CURRENCY),
                TemplateFields.placeholder(TemplateFields.NET_TOTAL),
                TemplateFields.placeholder(TemplateFields.LINE_NAME),
                TemplateFields.placeholder(TemplateFields.LINE_QUANTITY),
                TemplateFields.placeholder(TemplateFields.LINE_UNIT_PRICE),
                TemplateFields.placeholder(TemplateFields.NET_TOTAL),
                TemplateFields.placeholder(TemplateFields.TAX_TOTAL),
                TemplateFields.placeholder(TemplateFields.GROSS_TOTAL));
    }

    private static void writeDeflated(ZipOutputStream zos, String name, String text) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(text.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static long crc(byte[] data) {
        var crc = new CRC32();
        crc.update(data);
        return crc.getValue();
    }

    private static String styles() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" office:version="1.3">
                  <office:styles>
                    <style:style style:name="Standard" style:family="paragraph"/>
                  </office:styles>
                </office:document-styles>
                """;
    }

    private static String meta() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <office:document-meta xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:meta="urn:oasis:names:tc:opendocument:xmlns:meta:1.0" office:version="1.3">
                  <office:meta>
                    <meta:generator>E-Rechnung</meta:generator>
                  </office:meta>
                </office:document-meta>
                """;
    }

    private static String manifest() {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.3">
                  <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
                  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
                  <manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
                  <manifest:file-entry manifest:full-path="meta.xml" manifest:media-type="text/xml"/>
                </manifest:manifest>
                """;
    }

}
