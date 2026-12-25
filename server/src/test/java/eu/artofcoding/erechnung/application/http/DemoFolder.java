package eu.artofcoding.erechnung.application.http;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * The parts of the demo folder of OrgMe that belong to E-Rechnung (docs/adr/ADR-0010.md rule 9).
 * The other repositories read and write the same marker file.
 */
record DemoFolder(Path dataFolder, Path toImport) {

  static final String MARKER_FILE = ".demo-data";

  /** The folder has files and no marker, so it can hold data of the owner. */
  static final class NotADemoFolderException extends RuntimeException {

    NotADemoFolderException(Path demo) {
      super(demo + " has files and no " + MARKER_FILE + ". It stays unchanged.");
    }
  }

  /** Marks {@code demo} as the demo folder and empties both parts of E-Rechnung. */
  static DemoFolder prepare(Path demo) throws IOException {
    refuseFolderOfTheOwner(demo);
    Files.createDirectories(demo);
    var marker = demo.resolve(MARKER_FILE);
    if (!Files.exists(marker)) {
      Files.createFile(marker);
    }
    return new DemoFolder(
        emptied(demo.resolve("orgme/erechnung")), emptied(demo.resolve("to-import/erechnung")));
  }

  private static void refuseFolderOfTheOwner(Path demo) throws IOException {
    if (!Files.isDirectory(demo) || Files.exists(demo.resolve(MARKER_FILE))) {
      return;
    }
    try (var files = Files.list(demo)) {
      if (files.findAny().isPresent()) {
        throw new NotADemoFolderException(demo);
      }
    }
  }

  private static Path emptied(Path folder) throws IOException {
    if (Files.exists(folder)) {
      for (var path : deepestFirst(folder)) {
        Files.delete(path);
      }
    }
    return Files.createDirectories(folder);
  }

  private static List<Path> deepestFirst(Path folder) throws IOException {
    try (var paths = Files.walk(folder)) {
      return paths.sorted(Comparator.reverseOrder()).toList();
    }
  }
}
