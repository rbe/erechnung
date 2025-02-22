package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.application.IOUtils;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.xpath.XPathExpressionException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.ParseException;

public class InboundInvoice {

    private static final Logger LOGGER = LoggerFactory.getLogger(InboundInvoice.class);

    private final Path invoicePdf;

    private ZUGFeRDImporter zugferdImporter;

    public InboundInvoice(Path invoicePdf) {
        this.invoicePdf = invoicePdf;
    }

    public void extractZugferdXml() {
        try (var inputStream = Files.newInputStream(invoicePdf)) {
            zugferdImporter = new ZUGFeRDImporter(inputStream);
            //zugferdInvoiceImporter = new ZUGFeRDInvoiceImporter(inputStream);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        if (zugferdImporter.canParse()) {
            System.out.println(zugferdImporter.getIBAN());
            System.out.println(zugferdImporter.getAmount() + " " + zugferdImporter.getInvoiceCurrencyCode());
            try {
                var invoice = zugferdImporter.extractInvoice();
            } catch (XPathExpressionException | ParseException e) {
                throw new RuntimeException(e);
            }
            var xmlPath = IOUtils.changeExtension(invoicePdf, "zugferd.xml");
            try {
                Files.write(xmlPath, zugferdImporter.getRawXML(), StandardOpenOption.CREATE_NEW);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        } else {
            LOGGER.error("No ZUGFeRD data found in {}", invoicePdf);
        }
    }

}
