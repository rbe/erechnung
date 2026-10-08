package eu.artofcoding.erechnung.application;

import eu.artofcoding.erechnung.domain.InvoiceException;
import eu.artofcoding.erechnung.domain.impl.Domain;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import java.nio.file.Path;

@Command(name = "ERechnung", mixinStandardHelpOptions = true, version = "1.0")
public class Main implements Runnable {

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

    public static void main(String[] args) {
        var exitCode = new CommandLine(new Main()).execute(args);
        System.exit(exitCode);
    }

    @Override
    public void run() {
        if (selectedModeCount() > 1) {
            throw new InvoiceException("Specify only one operation per invocation");
        }
        var domain = new Domain();
        if (null != createZugferdPdfParameters) {
            domain.createZugferdPdf(createZugferdPdfParameters.tenantId,
                    createZugferdPdfParameters.customerId, createZugferdPdfParameters.invoiceId);
        } else if (null != extractZugferdPdfParameters) {
            domain.extractZugferdXml(extractZugferdPdfParameters.invoicePdf);
        } else if (null != checkZugferdPdfParameters) {
            domain.checkZugferdPdf(checkZugferdPdfParameters.invoicePdf);
        } else if (null != convertPdfAParameters) {
            domain.convertPdfToPdfA(convertPdfAParameters.sourcePdf, convertPdfAParameters.targetPdf);
        } else if (null != fromTemplateParameters) {
            new TemplateInvoiceService().createValidatedZugferdPdf(
                    fromTemplateParameters.json, fromTemplateParameters.template, fromTemplateParameters.output);
        }
        LOGGER.info("Done");
    }

    private int selectedModeCount() {
        var count = 0;
        if (null != createZugferdPdfParameters) {
            count++;
        }
        if (null != extractZugferdPdfParameters) {
            count++;
        }
        if (null != checkZugferdPdfParameters) {
            count++;
        }
        if (null != convertPdfAParameters) {
            count++;
        }
        if (null != fromTemplateParameters) {
            count++;
        }
        return count;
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

        @Option(names = {"-k", "--check"}, description = "Check ZUGFeRD-PDF", required = true)
        private Path invoicePdf;

    }

    static class FromTemplateParameters {

        @Option(names = {"-w", "--writer"}, description = "Create a validated ZUGFeRD PDF from a Writer template and JSON", required = true)
        private boolean writer;

        @Option(names = {"-j", "--json"}, description = "Invoice JSON (buyer, seller, lines, totals, tax, dates)", required = true)
        private Path json;

        @Option(names = {"-d", "--odt"}, description = "LibreOffice Writer template (.odt)", required = true)
        private Path template;

        @Option(names = {"-u", "--output"}, description = "Validated ZUGFeRD PDF to write", required = true)
        private Path output;

    }

    static class ConvertPdfAParameters {

        @Option(names = {"-a", "--pdfa"}, description = "Convert PDF to PDF/A", required = true)
        private Path sourcePdf;

        @Option(names = {"-o", "--out"}, description = "Output PDF/A file", required = false)
        private Path targetPdf;

    }

}
