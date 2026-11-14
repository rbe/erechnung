package eu.artofcoding.erechnung.application.template;

import eu.artofcoding.erechnung.domain.InvoiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Converts a Writer document to PDF/A-3b with LibreOffice in headless mode.
 * {@code soffice} is taken from the {@code SOFFICE} environment variable, then
 * from {@code PATH}, then from the usual Linux install locations.
 * <p>
 * A successful conversion needs a local LibreOffice install. Unit tests pass
 * another executable that only has to obey {@code --outdir} and write a PDF
 * named after the input document.
 */
public final class LibreOfficeConverter implements OdtToPdfConverter {

    private static final Logger LOGGER = LoggerFactory.getLogger(LibreOfficeConverter.class);

    /**
     * Writer PDF export with {@code SelectPdfVersion} 3, which is PDF/A-3b.
     */
    static final String PDF_A3_FILTER =
            "pdf:writer_pdf_Export:{\"SelectPdfVersion\":{\"type\":\"long\",\"value\":\"3\"}}";

    private static final int LOG_LIMIT = 64 * 1024;

    private final String executable;

    public LibreOfficeConverter() {
        this(null);
    }

    /**
     * @param executable soffice binary, or {@code null} to resolve the default
     */
    public LibreOfficeConverter(String executable) {
        this.executable = executable;
    }

    @Override
    public void convert(Path odt, Path targetPdf) {
        if (odt == null || !Files.isRegularFile(odt)) {
            throw new InvoiceException("Filled Writer document not found: " + odt);
        }
        if (targetPdf == null) {
            throw new InvoiceException("Visual PDF path is required");
        }
        var commandExecutable = executable == null ? resolveDefault() : executable;
        if (!Files.isExecutable(Path.of(commandExecutable))) {
            throw new InvoiceException("LibreOffice executable cannot be run: " + commandExecutable);
        }
        Path outDir = null;
        Path profile = null;
        Path logFile = null;
        try {
            outDir = Files.createTempDirectory("erechnung-soffice-");
            profile = Files.createTempDirectory("erechnung-soffice-profile-");
            logFile = Files.createTempFile("erechnung-soffice-", ".log");
            var installation = profile.toUri().toString();
            if (!installation.endsWith("/")) {
                installation = installation + "/";
            }
            var command = List.of(
                    commandExecutable,
                    "--headless",
                    "--norestore",
                    "--nolockcheck",
                    "--nologo",
                    "-env:UserInstallation=" + installation,
                    "--convert-to",
                    PDF_A3_FILTER,
                    "--outdir",
                    outDir.toAbsolutePath().toString(),
                    odt.toAbsolutePath().toString());
            LOGGER.info("Converting Writer document to PDF/A-3 with LibreOffice");
            LOGGER.debug("LibreOffice command: {}", command);
            var process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(logFile.toFile())
                    .start();
            var finished = process.waitFor(2, TimeUnit.MINUTES);
            if (!finished) {
                process.destroyForcibly();
                throw new InvoiceException("LibreOffice conversion timed out after 2 minutes");
            }
            var output = readLog(logFile);
            if (process.exitValue() != 0) {
                throw new InvoiceException("LibreOffice conversion failed (exit " + process.exitValue() + "): " + output);
            }
            var produced = outDir.resolve(basename(odt) + ".pdf");
            if (!Files.isRegularFile(produced)) {
                throw new InvoiceException("LibreOffice did not produce a PDF. Output: " + output);
            }
            var parent = targetPdf.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.move(produced, targetPdf, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (InvoiceException e) {
            throw e;
        } catch (IOException e) {
            throw new InvoiceException("LibreOffice conversion failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InvoiceException("LibreOffice conversion was interrupted", e);
        } finally {
            deleteTree(outDir);
            deleteTree(profile);
            deleteQuietly(logFile);
        }
    }

    static String resolveDefault() {
        var env = System.getenv("SOFFICE");
        if (env != null && !env.isBlank()) {
            if (!Files.isExecutable(Path.of(env))) {
                throw new InvoiceException("SOFFICE is not an executable: " + env);
            }
            return env;
        }
        var path = System.getenv("PATH");
        if (path != null) {
            for (var dir : path.split(File.pathSeparator)) {
                for (var name : List.of("soffice", "libreoffice")) {
                    var candidate = Path.of(dir, name);
                    if (Files.isExecutable(candidate)) {
                        return candidate.toString();
                    }
                }
            }
        }
        for (var candidate : List.of("/usr/bin/soffice", "/usr/bin/libreoffice",
                "/usr/lib/libreoffice/program/soffice")) {
            if (Files.isExecutable(Path.of(candidate))) {
                return candidate;
            }
        }
        throw new InvoiceException(
                "LibreOffice (soffice) was not found. Install LibreOffice or set SOFFICE to the soffice executable.");
    }

    private static String basename(Path odt) {
        var name = odt.getFileName().toString();
        var dot = name.lastIndexOf('.');
        return dot == -1 ? name : name.substring(0, dot);
    }

    private static String readLog(Path logFile) throws IOException {
        var text = Files.readString(logFile);
        if (text.length() <= LOG_LIMIT) {
            return text.trim();
        }
        return text.substring(0, LOG_LIMIT).trim();
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            LOGGER.warn("Could not delete {}", path, e);
        }
    }

    private static void deleteTree(Path root) {
        if (root == null || !Files.exists(root)) {
            return;
        }
        try (var walk = Files.walk(root)) {
            var paths = new ArrayList<Path>();
            walk.forEach(paths::add);
            paths.stream().sorted(Comparator.reverseOrder()).forEach(LibreOfficeConverter::deleteQuietly);
        } catch (IOException e) {
            LOGGER.warn("Could not delete {}", root, e);
        }
    }

}
