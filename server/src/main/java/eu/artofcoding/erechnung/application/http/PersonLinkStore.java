package eu.artofcoding.erechnung.application.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Keeps the link of a buyer to a person of OrgMe in {@code .person-links.json} of the data folder
 * (docs/adr/ADR-2027-01-01-swc.md). The invoice JSON never holds the link. One lock serialises
 * every change.
 */
final class PersonLinkStore {

  static final String FILE = ".person-links.json";

  private final Path file;

  private final ReentrantLock lock = new ReentrantLock();

  PersonLinkStore(DataFolder folder) {
    this.file = folder.root().resolve(FILE);
  }

  /** The id of the person of OrgMe of each linked buyer. */
  Map<BuyerKey, String> links() throws IOException {
    lock.lock();
    try {
      return read();
    } finally {
      lock.unlock();
    }
  }

  void link(BuyerKey buyer, String person) throws IOException {
    lock.lock();
    try {
      var links = read();
      links.put(buyer, person);
      write(links);
    } finally {
      lock.unlock();
    }
  }

  /** Removes the link of {@code buyer}. Without a link nothing changes. */
  void unlink(BuyerKey buyer) throws IOException {
    lock.lock();
    try {
      var links = read();
      if (links.remove(buyer) != null) {
        write(links);
      }
    } finally {
      lock.unlock();
    }
  }

  /**
   * Moves the link of {@code buyer} from {@code person} to {@code to}, or removes it when {@code
   * to} is null. Answers false and changes nothing when the buyer has no link to {@code person}.
   */
  boolean replace(BuyerKey buyer, String person, String to) throws IOException {
    lock.lock();
    try {
      var links = read();
      if (!person.equals(links.get(buyer))) {
        return false;
      }
      if (to == null) {
        links.remove(buyer);
      } else {
        links.put(buyer, to);
      }
      write(links);
      return true;
    } finally {
      lock.unlock();
    }
  }

  private Map<BuyerKey, String> read() throws IOException {
    var links = new LinkedHashMap<BuyerKey, String>();
    // Only a missing file means that there is no link. A damaged one must not start again.
    if (Files.notExists(file)) {
      return links;
    }
    for (var link : rows()) {
      if (!link.path("tenant").isInt()
          || !link.path("buyer").isTextual()
          || !link.path("person").isTextual()) {
        throw damaged();
      }
      var buyer = new BuyerKey(link.get("tenant").asInt(), link.get("buyer").asText());
      links.put(buyer, link.get("person").asText());
    }
    return links;
  }

  private JsonNode rows() throws IOException {
    JsonNode rows;
    try {
      rows = Replies.MAPPER.readTree(file.toFile()).path("links");
    } catch (JsonProcessingException e) {
      // The message of the parser can hold a part of the file, and the log must not.
      throw damaged();
    }
    if (!rows.isArray()) {
      throw damaged();
    }
    return rows;
  }

  private static IOException damaged() {
    return new IOException(
        "The file " + FILE + " is damaged. Restore it, or delete it to start without links.");
  }

  private void write(Map<BuyerKey, String> links) throws IOException {
    var content = Replies.MAPPER.createObjectNode();
    var rows = content.putArray("links");
    links.forEach((buyer, person) ->
        rows.addObject()
            .put("tenant", buyer.tenant())
            .put("buyer", buyer.id())
            .put("person", person));
    JsonFile.replace(file, content);
  }
}
