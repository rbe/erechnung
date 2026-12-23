package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Marks a Writer document (.odt) as a Writer template (.ott). Odisee stores only templates. The two
 * file types differ in the media type alone, which stands in the entry {@code mimetype} and in the
 * manifest.
 */
final class WriterTemplate {

  static final String DOCUMENT_TYPE = "application/vnd.oasis.opendocument.text";

  static final String TEMPLATE_TYPE = DOCUMENT_TYPE + "-template";

  private static final String MIMETYPE_ENTRY = "mimetype";

  private static final String MANIFEST_ENTRY = "META-INF/manifest.xml";

  private WriterTemplate() {
    throw new AssertionError();
  }

  /** The bytes of {@code odt} with the media type of a template. */
  static byte[] bytesOf(Path odt) {
    var buffer = new ByteArrayOutputStream();
    try (var zis = new ZipInputStream(new ByteArrayInputStream(Files.readAllBytes(odt)));
        var zos = new ZipOutputStream(buffer)) {
      ZipEntry entry;
      while ((entry = zis.getNextEntry()) != null) {
        var name = entry.getName();
        OdtTemplateFiller.writeEntry(
            zos, name, marked(name, zis.readAllBytes()), MIMETYPE_ENTRY.equals(name));
      }
    } catch (IOException e) {
      throw new InvoiceException("Could not read the filled Writer document", e);
    }
    return buffer.toByteArray();
  }

  private static byte[] marked(String name, byte[] data) {
    if (MIMETYPE_ENTRY.equals(name)) {
      return TEMPLATE_TYPE.getBytes(StandardCharsets.US_ASCII);
    }
    if (MANIFEST_ENTRY.equals(name)) {
      return new String(data, StandardCharsets.UTF_8)
          .replace('"' + DOCUMENT_TYPE + '"', '"' + TEMPLATE_TYPE + '"')
          .getBytes(StandardCharsets.UTF_8);
    }
    return data;
  }
}
