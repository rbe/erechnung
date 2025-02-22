package eu.artofcoding.erechnung.application;

import java.nio.file.Path;

public final class IOUtils {

    private IOUtils() {
        throw new AssertionError();
    }

    public static Path changeExtension(Path filePath, String newExtension) {
        var fileName = filePath.getFileName().toString();
        var lastDot = fileName.lastIndexOf(".");
        // Falls keine Extension vorhanden ist, einfach neue hinzufügen
        var newFileName = (lastDot == -1) ? fileName + "." + newExtension
                : fileName.substring(0, lastDot) + "." + newExtension;
        return filePath.resolveSibling(newFileName);
    }

}
