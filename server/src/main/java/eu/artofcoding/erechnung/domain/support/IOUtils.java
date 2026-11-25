package eu.artofcoding.erechnung.domain.support;

import java.nio.file.Path;

/** File-name helpers for ZUGFeRD create and extract. */
public final class IOUtils {

    private IOUtils() {
        throw new AssertionError();
    }

    /**
     * Replaces the extension of {@code filePath}. A name with no dot, and a dotfile such as {@code
     * .gitignore}, keeps its name and gains {@code .newExtension}. A path with no file name, such
     * as the filesystem root, is rejected.
     */
    public static Path changeExtension(Path filePath, String newExtension) {
        if (filePath == null) {
            throw new IllegalArgumentException("File path is required");
        }
        if (newExtension == null || newExtension.isBlank()) {
            throw new IllegalArgumentException("File extension is required");
        }
        var fileName = filePath.getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("File path has no file name: " + filePath);
        }
        var name = fileName.toString();
        if (".".equals(name) || "..".equals(name)) {
            throw new IllegalArgumentException("File path has no file name: " + filePath);
        }
        var lastDot = name.lastIndexOf('.');
        var newFileName =
                lastDot <= 0
                        ? name + "." + newExtension
                        : name.substring(0, lastDot) + "." + newExtension;
        return filePath.resolveSibling(newFileName);
    }
}
