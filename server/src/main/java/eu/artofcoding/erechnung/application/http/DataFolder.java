package eu.artofcoding.erechnung.application.http;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * The data folder of subsystem mode (docs/adr/ADR-0010.md rules 4 and 5). Every path of a request
 * resolves inside it, every path of an answer is relative to it, and the token file stays out of
 * reach. The folder {@code tls} holds the private key and stays out of reach too.
 */
public final class DataFolder {

  /** The folder of the certificate and the private key, below the root. */
  public static final String TLS_FOLDER = "tls";

  private final Path root;

  private final Path tokenFile;

  private DataFolder(Path root, Path tokenFile) {
    this.root = root;
    this.tokenFile = tokenFile;
  }

  /**
   * @param tokenFile the token file, or {@code null} when none is set
   */
  public static DataFolder of(Path folder, Path tokenFile) throws IOException {
    Files.createDirectories(folder);
    var root = folder.toRealPath();
    var token = tokenFile == null ? null : root.resolve(tokenFile).toAbsolutePath().normalize();
    return new DataFolder(root, token);
  }

  public Path root() {
    return root;
  }

  private static final String SETTINGS_FILE = "erechnung.properties";

  /**
   * Resolves a path of an invoice request. An absolute path, one that leaves the folder, a dot
   * name, or the settings file is a 400, so no operation writes over the number state or the
   * settings.
   */
  Path resolveRequestPath(String path) {
    if (Path.of(path).isAbsolute()) {
      throw new RequestFailure(400, "The path must be relative to the data folder.");
    }
    var resolved = inside(root.resolve(path).normalize());
    if (isPrivate(resolved) || !hasNoDotSegment(resolved) || namesSettings(resolved)) {
      throw new RequestFailure(400, "The path is not allowed.");
    }
    return resolved;
  }

  /** Resolves the name of a file route, with the segment rules of rule 5. */
  Path resolveFileName(String name) {
    for (var segment : name.split("/", -1)) {
      refuseSegment(segment);
    }
    var file = inside(root.resolve(name).normalize());
    if (isPrivate(file)) {
      throw new RequestFailure(404, "No such file.");
    }
    return file;
  }

  /** The path of an answer: relative to the folder, with {@code /}. */
  String relative(Path path) {
    var absolute = path.toAbsolutePath().normalize();
    return root.relativize(absolute).toString().replace('\\', '/');
  }

  /** Each regular file under the folder, sorted by name, without the token file and dot names. */
  List<Path> files() throws IOException {
    var found = new ArrayList<Path>();
    try (Stream<Path> walk = Files.walk(root)) {
      walk.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
          .filter(p -> !isPrivate(p))
          .filter(this::hasNoDotSegment)
          .forEach(found::add);
    }
    found.sort(Comparator.comparing(this::relative));
    return found;
  }

  private boolean isPrivate(Path path) {
    return path.equals(tokenFile) || path.startsWith(root.resolve(TLS_FOLDER));
  }

  private boolean hasNoDotSegment(Path file) {
    for (var segment : root.relativize(file)) {
      if (segment.toString().startsWith(".")) {
        return false;
      }
    }
    return true;
  }

  private boolean namesSettings(Path file) {
    for (var segment : root.relativize(file)) {
      // Ignoring case covers a data folder on a file system that ignores it.
      if (segment.toString().equalsIgnoreCase(SETTINGS_FILE)) {
        return true;
      }
    }
    return false;
  }

  private Path inside(Path candidate) {
    if (!candidate.startsWith(root) || candidate.equals(root)) {
      throw new RequestFailure(400, "The path leaves the data folder.");
    }
    var existing = candidate;
    while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
      existing = existing.getParent();
    }
    try {
      if (existing != null && !existing.toRealPath().startsWith(root)) {
        throw new RequestFailure(400, "The path leaves the data folder.");
      }
    } catch (IOException e) {
      throw new RequestFailure(400, "The path cannot be read.");
    }
    return candidate;
  }

  private static void refuseSegment(String segment) {
    if (segment.isEmpty() || segment.startsWith(".") || segment.indexOf('\\') >= 0) {
      throw new RequestFailure(400, "The file name is not allowed.");
    }
    for (var i = 0; i < segment.length(); i++) {
      if (Character.isISOControl(segment.charAt(i))) {
        throw new RequestFailure(400, "The file name is not allowed.");
      }
    }
  }
}
