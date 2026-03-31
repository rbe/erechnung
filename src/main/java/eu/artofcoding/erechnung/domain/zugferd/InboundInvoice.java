package eu.artofcoding.erechnung.domain.zugferd;

import eu.artofcoding.erechnung.application.IOUtils;
import org.mustangproject.Item;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.xpath.XPathExpressionException;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.text.ParseException;

public class InboundInvoice {

    private static final Logger LOGGER = LoggerFactory.getLogger(InboundInvoice.class);

    private final Path invoicePdf;

    protected ZUGFeRDImporter zugferdImporter;

    public InboundInvoice(Path invoicePdf) {
        this.invoicePdf = invoicePdf;
    }

    protected void initImporter() {
        try (var inputStream = Files.newInputStream(invoicePdf)) {
            zugferdImporter = new ZUGFeRDImporter(inputStream);
            //zugferdInvoiceImporter = new ZUGFeRDInvoiceImporter(inputStream);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void extractZugferdXml() {
        if (null == zugferdImporter) {
            initImporter();
        }
        if (zugferdImporter.canParse()) {
            LOGGER.debug("IBAN: {}, Amount: {} {}", zugferdImporter.getIBAN(), zugferdImporter.getAmount(), zugferdImporter.getInvoiceCurrencyCode());
            try {
                var invoice = zugferdImporter.extractInvoice();
            } catch (XPathExpressionException | ParseException e) {
                throw new RuntimeException(e);
            }
            var xmlPath = IOUtils.changeExtension(invoicePdf, "zugferd.xml");
            try {
                Files.write(xmlPath, zugferdImporter.getRawXML(), StandardOpenOption.CREATE_NEW);
                LOGGER.info("ZUGFeRD XML extracted and saved to {}", xmlPath);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        } else {
            LOGGER.error("No ZUGFeRD data found in {}", invoicePdf);
        }
    }

    public void checkZugferdInvoice() {
        if (null == zugferdImporter) {
            initImporter();
        }
        if (zugferdImporter.canParse()) {
            try {
                var invoice = zugferdImporter.extractInvoice();
                var calculatedNet = BigDecimal.ZERO;
                var calculatedTax = BigDecimal.ZERO;
                for (var item : invoice.getZFItems()) {
                    if (item instanceof Item) {
                        var i = (Item) item;
                        var lineTotal = i.getLineTotalAmount();
                        var tax = i.getTax();
                        calculatedNet = calculatedNet.add(lineTotal);
                        if (tax != null) {
                            calculatedTax = calculatedTax.add(tax);
                        }
                    }
                }
                var calculatedGross = calculatedNet.add(calculatedTax);
                var headerNet = new BigDecimal(zugferdImporter.getTaxBasisTotalAmount());
                var headerTax = new BigDecimal(zugferdImporter.getTaxTotalAmount());
                var headerGross = new BigDecimal(zugferdImporter.getAmount());
                LOGGER.debug("Check results:");
                LOGGER.debug("Calculated Net: {} | Header Net: {}", calculatedNet, headerNet);
                LOGGER.debug("Calculated Tax: {} | Header Tax: {}", calculatedTax, headerTax);
                LOGGER.debug("Calculated Gross: {} | Header Gross: {}", calculatedGross, headerGross);
                if (calculatedGross.compareTo(headerGross) == 0) {
                    LOGGER.info("Gross Amount Matches!");
                } else {
                    LOGGER.error("Gross Amount Mismatch!");
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

}
