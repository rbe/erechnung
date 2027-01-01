package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Writes a JSON file of the server so that a stop in the middle leaves the old file. */
final class JsonFile {

  private JsonFile() {
    throw new AssertionError();
  }

  static void replace(Path file, JsonNode content) throws IOException {
    Files.createDirectories(file.getParent());
    var staging = Files.createTempFile(file.getParent(), ".state-", ".part");
    try {
      Replies.MAPPER.writeValue(staging.toFile(), content);
      // Without this a power loss after the move can leave an empty file.
      try (var channel = FileChannel.open(staging, StandardOpenOption.WRITE)) {
        channel.force(true);
      }
      Files.move(
          staging, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    } finally {
      Files.deleteIfExists(staging);
    }
  }
}
