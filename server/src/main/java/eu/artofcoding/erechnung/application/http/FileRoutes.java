package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import eu.artofcoding.erechnung.domain.numbering.InvoiceNumber;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.regex.Pattern;

/**
 * {@code GET /files}, {@code GET /files/{name}}, and {@code PUT /files/{name}} of subsystem mode
 * (docs/adr/ADR-0010.md rule 5).
 */
final class FileRoutes {

  static final String PREFIX = "/files";

  static final long MAX_UPLOAD_BYTES = 25L * 1024 * 1024;

  /** The JSON of a number that the server can give. Another name is an ordinary file. */
  private static final Pattern INVOICE_JSON =
      Pattern.compile("invoices/([1-9][0-9]{2}(?!0000\\.)(?:[0-9]{4}|[1-9][0-9]{4,14}))\\.json");

  private final DataFolder folder;

  private final LinkCleanup links;

  FileRoutes(DataFolder folder, LinkCleanup links) {
    this.folder = folder;
    this.links = links;
  }

  static boolean matches(String path) {
    return path.equals(PREFIX) || path.startsWith(PREFIX + "/");
  }

  void handle(HttpExchange exchange, String path, String method) throws IOException {
    if (path.equals(PREFIX) && "GET".equals(method)) {
      list(exchange);
    } else if (path.length() > PREFIX.length() + 1 && "GET".equals(method)) {
      download(exchange, folder.resolveFileName(nameOf(path)));
    } else if (path.length() > PREFIX.length() + 1 && "PUT".equals(method)) {
      upload(exchange, folder.resolveFileName(nameOf(path)));
    } else {
      throw new RequestFailure(404, "No such operation");
    }
  }

  private void list(HttpExchange exchange) throws IOException {
    var body = Replies.MAPPER.createObjectNode();
    var files = body.putArray("files");
    for (var file : folder.files()) {
      files.add(entry(file));
    }
    Replies.json(exchange, 200, body);
  }

  private static void download(HttpExchange exchange, Path file) throws IOException {
    if (!Files.isRegularFile(file)) {
      throw new RequestFailure(404, "No such file.");
    }
    exchange.getResponseHeaders().set("Content-Type", "application/octet-stream");
    exchange.sendResponseHeaders(200, Files.size(file));
    try (var output = exchange.getResponseBody()) {
      Files.copy(file, output);
    }
    Replies.logAnswer(exchange, 200);
  }

  private void upload(HttpExchange exchange, Path file) throws IOException {
    refuseDeclaredSize(exchange.getRequestHeaders().getFirst("Content-Length"));
    if (Files.isDirectory(file)) {
      throw new RequestFailure(400, "The name is a folder.");
    }
    var existed = Files.exists(file);
    Files.createDirectories(file.getParent());
    var staging = Files.createTempFile(file.getParent(), ".upload-", ".part");
    try {
      copyLimited(exchange.getRequestBody(), staging);
      replace(file, staging);
    } finally {
      Files.deleteIfExists(staging);
    }
    Replies.json(exchange, existed ? 200 : 201, entry(file));
  }

  /** Another buyer in an invoice JSON can leave the earlier buyer without an invoice. */
  private void replace(Path file, Path staging) throws IOException {
    LinkCleanup.Change move =
        () ->
            Files.move(
                staging, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    var invoice = INVOICE_JSON.matcher(folder.relative(file));
    if (invoice.matches()) {
      links.after(InvoiceNumber.parse(invoice.group(1)), move);
    } else {
      move.run();
    }
  }

  private static void refuseDeclaredSize(String contentLength) {
    if (contentLength == null) {
      return;
    }
    try {
      if (Long.parseLong(contentLength.strip()) > MAX_UPLOAD_BYTES) {
        throw tooLarge();
      }
    } catch (NumberFormatException e) {
      throw new RequestFailure(400, "Content-Length is not a number.");
    }
  }

  private static void copyLimited(InputStream input, Path target) throws IOException {
    try (var output = Files.newOutputStream(target)) {
      var buffer = new byte[64 * 1024];
      long total = 0;
      int read;
      while ((read = input.read(buffer)) != -1) {
        total += read;
        if (total > MAX_UPLOAD_BYTES) {
          throw tooLarge();
        }
        output.write(buffer, 0, read);
      }
    }
  }

  private static RequestFailure tooLarge() {
    return new RequestFailure(413, "The file is larger than 25 MB.");
  }

  private ObjectNode entry(Path file) throws IOException {
    return Replies.MAPPER
        .createObjectNode()
        .put("name", folder.relative(file))
        .put("size", Files.size(file))
        .put("modified", Files.getLastModifiedTime(file).toInstant().toString());
  }

  private static String nameOf(String path) {
    return path.substring(PREFIX.length() + 1);
  }
}
