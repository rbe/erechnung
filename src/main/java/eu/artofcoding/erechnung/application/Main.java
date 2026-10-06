package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.domain.impl.Domain;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Path;
import java.util.concurrent.Callable;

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

    public static void main(String[] args) {
        var exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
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
        if (selected == 0) {
            LOGGER.error("No operation selected. Run with --help.");
            return 2;
        }
        if (selected > 1) {
            LOGGER.error("Choose one operation: create (-p), extract (-x), check (-k), or PDF/A (-a).");
            return 2;
        }
        var domain = new Domain();
        if (createZugferdPdfParameters != null) {
            domain.createZugferdPdf(createZugferdPdfParameters.tenantId,
                    createZugferdPdfParameters.customerId, createZugferdPdfParameters.invoiceId);
        } else if (extractZugferdPdfParameters != null) {
            if (!domain.extractZugferdXml(extractZugferdPdfParameters.invoicePdf)) {
                return 1;
            }
        } else if (checkZugferdPdfParameters != null) {
            var outcome = domain.checkZugferdPdf(checkZugferdPdfParameters.invoicePdf);
            if (!outcome.valid()) {
                return 1;
            }
        } else {
            domain.convertPdfToPdfA(convertPdfAParameters.sourcePdf, convertPdfAParameters.targetPdf);
        }
        LOGGER.info("Done");
        return 0;
    }

    static class CreateZugferdPdfParameters {

        @Option(names = {"-p", "--pdf"}, description = "Create ZUGFeRD-PDF", required = true)
        private boolean createZugferdPdf;

        @Option(names = {"-t", "--tenant"}, description = "Tenant ID", required = true)
        private String tenantId;

        @Option(names = {"-c", "--customer"}, description = "Customer ID", required = true)
        private String customerId;

        @Option(names = {"-i", "--invoice"}, description = "Invoice ID", required = true)
        private String invoiceId;

    }

    static class ExtractZugferdPdfParameters {

        @Option(names = {"-x", "--xml"}, description = "Extract ZUGFeRD-XML from PDF", required = true)
        private boolean extractZugferdXml;

        @Option(names = {"-f", "--file"}, description = "ZUGFeRD-PDF to extract XML", required = true)
        private Path invoicePdf;

    }

    static class CheckZugferdPdfParameters {

        @Option(names = {"-k", "--check"}, description = "Check ZUGFeRD-PDF (PDF/A-3 and EN 16931). Exits with code 1 when invalid.", required = true)
        private Path invoicePdf;

    }

    static class ConvertPdfAParameters {

        @Option(names = {"-a", "--pdfa"}, description = "Convert PDF to PDF/A-3B", required = true)
        private Path sourcePdf;

        @Option(names = {"-o", "--out"}, description = "Output PDF/A file", required = false)
        private Path targetPdf;

    }

}
