package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.application.http.InvoiceHttpServer;
import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.impl.Domain;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

@Command(name = "ERechnung", mixinStandardHelpOptions = true, version = "1.0.0")
public class Main implements Callable<Integer> {

    private static final Logger LOGGER = LoggerFactory.getLogger(Main.class);

    @ArgGroup(exclusive = false)
    private CreateZugferdPdfParameters createZugferdPdfParameters;

    @ArgGroup(exclusive = false)
    private ExtractZugferdPdfParameters extractZugferdPdfParameters;

    @ArgGroup(exclusive = false)
    private CheckZugferdPdfParameters checkZugferdPdfParameters;

    @ArgGroup(exclusive = false)
    private ConvertPdfAParameters convertPdfAParameters;

    @ArgGroup(exclusive = false)
    private FromTemplateParameters fromTemplateParameters;

    @ArgGroup(exclusive = false)
    private ServeParameters serveParameters;

    @Spec private CommandSpec spec;

    private InvoiceHttpServer server;

    public static void main(String[] args) {
        var command = new Main();
        var exitCode = new CommandLine(command).execute(args);
        // A running HTTP server stops from the shutdown hook. System.exit here would
        // deadlock a JVM that is already shutting down.
        if (command.server == null) {
            System.exit(exitCode);
        }
    }

    @Override
    public Integer call() {
        var selected = 0;
        if (createZugferdPdfParameters != null) {
            selected++;
        }
        if (extractZugferdPdfParameters != null) {
            selected++;
        }
        if (checkZugferdPdfParameters != null) {
            selected++;
        }
        if (convertPdfAParameters != null) {
            selected++;
        }
        if (fromTemplateParameters != null) {
            selected++;
        }
        if (serveParameters != null) {
            selected++;
        }
        if (selected == 0) {
            report("No operation selected. Run with --help.");
            return 2;
        }
        if (selected > 1) {
            report(
                    "Choose one operation: create (-p), extract (-x), check (-k), PDF/A (-a), Writer template (-w), or HTTPS (--serve).");
            return 2;
        }
        if (serveParameters != null) {
            return serve();
        }
        try {
            var domain = new Domain();
            if (createZugferdPdfParameters != null) {
                domain.createZugferdPdf(
                        createZugferdPdfParameters.tenantId,
                        createZugferdPdfParameters.customerId,
                        createZugferdPdfParameters.invoiceId);
            } else if (extractZugferdPdfParameters != null) {
                if (!domain.extractZugferdXml(extractZugferdPdfParameters.invoicePdf)) {
                    return 1;
                }
            } else if (checkZugferdPdfParameters != null) {
                var outcome = domain.checkZugferdPdf(checkZugferdPdfParameters.invoicePdf);
                if (!outcome.valid()) {
                    return 1;
                }
            } else if (fromTemplateParameters != null) {
                new TemplateInvoiceService()
                        .createValidatedZugferdPdf(
                                fromTemplateParameters.json,
                                fromTemplateParameters.template,
                                fromTemplateParameters.output);
            } else {
                domain.convertPdfToPdfA(
                        convertPdfAParameters.sourcePdf, convertPdfAParameters.targetPdf);
            }
        } catch (InvoiceException | IllegalStateException | IllegalArgumentException e) {
            LOGGER.debug("Command failed", e);
            report(e.getMessage() == null ? e.toString() : e.getMessage());
            return 1;
        }
        LOGGER.info("Done");
        return 0;
    }

    /**
     * Serves the invoice operations until the process is stopped. ORGME_SUBSYSTEM_DIR and
     * ORGME_TOKEN_FILE add the data folder and the token (docs/adr/ADR-0010.md).
     */
    private int serve() {
        return serve(SubsystemEnvironment.from(System.getenv()));
    }

    int serve(SubsystemEnvironment environment) {
        var host =
                environment.subsystemMode()
                        ? SubsystemEnvironment.SUBSYSTEM_HOST
                        : serveParameters.host;
        var port =
                environment.subsystemMode()
                        ? SubsystemEnvironment.SUBSYSTEM_PORT
                        : serveParameters.port;
        if (host == null || host.isBlank()) {
            report("HTTPS host is required");
            return 2;
        }
        if (port < 0 || port > 65535) {
            report("HTTPS port must be between 0 and 65535");
            return 2;
        }
        InvoiceHttpServer.Options options;
        try {
            options = environment.serverOptions();
        } catch (IOException | IllegalStateException e) {
            LOGGER.error("Could not prepare the data folder, the token file, or the TLS files", e);
            report(
                    e.getMessage() == null
                            ? "Could not read the TLS files or the token file"
                            : e.getMessage());
            return 1;
        }
        try {
            server = InvoiceHttpServer.start(host, port, options);
        } catch (IOException e) {
            LOGGER.error("Could not serve the invoice API on {}:{}", host, port, e);
            report(e.getMessage() == null ? "Could not serve the invoice API" : e.getMessage());
            return 1;
        }
        LOGGER.info(
                "Serving the invoice API at https://{}:{}/, data folder {}, token {}",
                host,
                server.port(),
                options.dataFolder() == null ? "none" : options.dataFolder().root(),
                options.token() == null ? "off" : "on");
        var running = server;
        Runtime.getRuntime()
                .addShutdownHook(
                        new Thread(
                                () -> {
                                    LOGGER.info("Stopping the invoice API");
                                    running.close();
                                },
                                "erechnung-http-stop"));
        try {
            running.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            running.close();
        }
        return 0;
    }

    private void report(String message) {
        spec.commandLine().getErr().println(message);
    }

    static class CreateZugferdPdfParameters {

        @Option(
                names = {"-p", "--pdf"},
                description = "Create ZUGFeRD-PDF",
                required = true)
        private boolean createZugferdPdf;

        @Option(
                names = {"-t", "--tenant"},
                description = "Tenant ID",
                required = true)
        private String tenantId;

        @Option(
                names = {"-c", "--customer"},
                description = "Customer ID",
                required = true)
        private String customerId;

        @Option(
                names = {"-i", "--invoice"},
                description = "Invoice ID",
                required = true)
        private String invoiceId;
    }

    static class ExtractZugferdPdfParameters {

        @Option(
                names = {"-x", "--xml"},
                description = "Extract ZUGFeRD-XML from PDF",
                required = true)
        private boolean extractZugferdXml;

        @Option(
                names = {"-f", "--file"},
                description = "ZUGFeRD-PDF to extract XML",
                required = true)
        private Path invoicePdf;
    }

    static class CheckZugferdPdfParameters {

        @Option(
                names = {"-k", "--check"},
                description =
                        "Check ZUGFeRD-PDF (PDF/A-3 and EN 16931). Exits with code 1 when invalid.",
                required = true)
        private Path invoicePdf;
    }

    static class FromTemplateParameters {

        @Option(
                names = {"-w", "--writer"},
                description = "Create a validated ZUGFeRD PDF from a Writer template and JSON",
                required = true)
        private boolean writer;

        @Option(
                names = {"-j", "--json"},
                description = "Invoice JSON (buyer, seller, lines, totals, tax, dates)",
                required = true)
        private Path json;

        @Option(
                names = {"-d", "--odt"},
                description = "LibreOffice Writer template (.odt)",
                required = true)
        private Path template;

        @Option(
                names = {"-u", "--output"},
                description = "Validated ZUGFeRD PDF to write",
                required = true)
        private Path output;
    }

    static class ConvertPdfAParameters {

        @Option(
                names = {"-a", "--pdfa"},
                description = "Convert PDF to PDF/A-3B",
                required = true)
        private Path sourcePdf;

        @Option(
                names = {"-o", "--out"},
                description = "Output PDF/A file",
                required = false)
        private Path targetPdf;
    }

    static class ServeParameters {

        @Option(
                names = {"-s", "--serve"},
                description = "Serve the invoice operations over HTTPS",
                required = true)
        private boolean serve;

        // The defaults stand in the annotations: picocli fills an option group
        // only when --serve is given, so a field initializer shows as null in help.
        // 8449 is the port of erechnung in references/ports.md of r-github-pipeline.
        @Option(
                names = "--port",
                defaultValue = "8449",
                description = "HTTPS port (default ${DEFAULT-VALUE})")
        private int port;

        @Option(
                names = "--host",
                defaultValue = "127.0.0.1",
                description = "Bind address (default ${DEFAULT-VALUE})")
        private String host;
    }
}
