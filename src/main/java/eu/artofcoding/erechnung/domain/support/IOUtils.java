package eu.artofcoding.erechnung.domain.support;

import java.nio.file.Path;

/**
 * File-name helpers for ZUGFeRD create and extract.
 */
public final class IOUtils {

    private IOUtils() {
        throw new AssertionError();
    }

    /**
     * Replaces the segment after the last dot with {@code newExtension}.
     * When the name has no dot, {@code newExtension} is appended.
     * A leading dot counts as that separator, so {@code .gitignore} becomes {@code .xml}.
     */
    public static Path changeExtension(Path filePath, String newExtension) {
        var fileName = filePath.getFileName().toString();
        var lastDot = fileName.lastIndexOf(".");
        var newFileName = (lastDot == -1) ? fileName + "." + newExtension
                : fileName.substring(0, lastDot) + "." + newExtension;
        return filePath.resolveSibling(newFileName);
    }

}
