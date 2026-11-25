package eu.artofcoding.erechnung.domain.invoice;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import eu.artofcoding.erechnung.domain.InvoiceException;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the JSON description that replaces the Excel invoice sheets for the Writer-template
 * command. Field names are {@link TemplateFields}. A missing {@code currency} becomes {@code EUR},
 * matching the Excel export. A missing {@code totals} object is calculated from the lines. When
 * {@code totals} is present it must match that calculation. Unknown JSON fields are ignored.
 */
public final class InvoiceJson {

    private static final Logger LOGGER = LoggerFactory.getLogger(InvoiceJson.class);

    private static final ObjectMapper MAPPER =
            new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private InvoiceJson() {
        throw new AssertionError();
    }

    public static InvoiceDescription read(Path path) {
        if (path == null || !Files.isRegularFile(path)) {
            throw new InvoiceException("Invoice JSON not found: " + path);
        }
        try {
            return read(Files.readString(path));
        } catch (IOException e) {
            throw new InvoiceException("Could not read invoice JSON: " + path, e);
        }
    }

    public static InvoiceDescription read(String json) {
        if (json == null || json.isBlank()) {
            throw new InvoiceException("Invoice JSON is empty");
        }
        try {
            return parse(MAPPER.readTree(json));
        } catch (InvoiceException e) {
            throw e;
        } catch (JsonProcessingException e) {
            throw new InvoiceException("Invoice JSON is not valid: " + e.getOriginalMessage(), e);
        }
    }

    private static InvoiceDescription parse(JsonNode root) {
        if (root == null || !root.isObject()) {
            throw new InvoiceException("Invoice JSON must be an object");
        }
        var sellerNode = requiredObject(root, TemplateFields.SELLER);
        var buyerNode = requiredObject(root, TemplateFields.BUYER);
        var seller = seller(sellerNode);
        var lines = lines(requiredArray(root, TemplateFields.LINES), seller.smallBusiness());
        InvoiceTotals declared = null;
        if (root.has(TemplateFields.TOTALS) && !root.get(TemplateFields.TOTALS).isNull()) {
            var totals = requiredObject(root, TemplateFields.TOTALS);
            declared =
                    new InvoiceTotals(
                            requiredDecimal(totals, TemplateFields.NET, true),
                            requiredDecimal(totals, TemplateFields.TAX, true),
                            requiredDecimal(totals, TemplateFields.GROSS, true));
        }
        var currencyNode = root.get(TemplateFields.CURRENCY);
        var currency =
                currencyNode == null || currencyNode.isNull()
                        ? TemplateFields.DEFAULT_CURRENCY
                        : requiredScalar(root, TemplateFields.CURRENCY);
        var description =
                new InvoiceDescription(
                        requiredScalar(root, TemplateFields.INVOICE_NUMBER),
                        requiredDate(root, TemplateFields.ISSUE_DATE),
                        requiredDate(root, TemplateFields.DELIVERY_PERIOD_START),
                        requiredDate(root, TemplateFields.DELIVERY_PERIOD_END),
                        requiredDate(root, TemplateFields.DUE_DATE),
                        currency,
                        seller,
                        buyer(buyerNode),
                        lines,
                        declared);
        LOGGER.info(
                "Read invoice {} with {} line(s)",
                description.invoiceNumber(),
                description.lines().size());
        return description;
    }

    private static Seller seller(JsonNode node) {
        var smallBusiness = optionalBoolean(node, TemplateFields.SMALL_BUSINESS, false);
        if (smallBusiness) {
            LOGGER.warn("Seller is a small business; line VAT is exported as 0");
        }
        return new Seller(
                requiredScalar(node, TemplateFields.SELLER_NAME),
                requiredScalar(node, TemplateFields.SELLER_ADDRESS),
                requiredScalar(node, TemplateFields.SELLER_ZIP),
                requiredScalar(node, TemplateFields.SELLER_CITY),
                requiredScalar(node, TemplateFields.SELLER_COUNTRY),
                optionalText(node, TemplateFields.CONTACT),
                requiredScalar(node, TemplateFields.SELLER_TAX_ID),
                smallBusiness
                        ? optionalText(node, TemplateFields.SELLER_VAT_ID)
                        : requiredScalar(node, TemplateFields.SELLER_VAT_ID),
                requiredScalar(node, TemplateFields.SELLER_IBAN),
                requiredScalar(node, TemplateFields.SELLER_BIC),
                smallBusiness);
    }

    private static Buyer buyer(JsonNode node) {
        return new Buyer(
                requiredScalar(node, TemplateFields.BUYER_ID),
                requiredScalar(node, TemplateFields.BUYER_NAME),
                requiredScalar(node, TemplateFields.BUYER_ADDRESS),
                requiredScalar(node, TemplateFields.BUYER_ZIP),
                requiredScalar(node, TemplateFields.BUYER_CITY),
                requiredScalar(node, TemplateFields.BUYER_COUNTRY),
                optionalText(node, TemplateFields.CONTACT_NAME),
                optionalText(node, TemplateFields.EMAIL));
    }

    private static ArrayList<InvoiceLine> lines(JsonNode array, boolean smallBusiness) {
        var lines = new ArrayList<InvoiceLine>();
        for (var line : array) {
            if (!line.isObject()) {
                throw new InvoiceException("Invoice JSON line must be an object");
            }
            var vat = requiredDecimal(line, TemplateFields.VAT_PERCENT, true);
            if (smallBusiness && vat.signum() > 0) {
                LOGGER.warn(
                        "Ignoring VAT {} on a line because the seller is a small business",
                        vat.toPlainString());
            }
            lines.add(
                    new InvoiceLine(
                            requiredDecimal(line, TemplateFields.QUANTITY, false),
                            requiredScalar(line, TemplateFields.NAME),
                            optionalText(line, TemplateFields.DESCRIPTION),
                            requiredDecimal(line, TemplateFields.UNIT_PRICE, true),
                            vat));
        }
        return lines;
    }

    private static JsonNode requiredObject(JsonNode parent, String field) {
        var child = parent.get(field);
        if (child == null || child.isNull() || !child.isObject()) {
            throw new InvoiceException("Invoice JSON is missing object '" + field + "'");
        }
        return child;
    }

    private static JsonNode requiredArray(JsonNode parent, String field) {
        var child = parent.get(field);
        if (child == null || child.isNull() || !child.isArray()) {
            throw new InvoiceException("Invoice JSON is missing array '" + field + "'");
        }
        return child;
    }

    private static String requiredScalar(JsonNode parent, String qualified) {
        var child = parent.get(childName(qualified));
        if (child == null || child.isNull()) {
            throw new InvoiceException(
                    "Invoice JSON is missing required field '" + qualified + "'");
        }
        String value;
        if (child.isTextual()) {
            value = child.asText().trim();
        } else if (child.isNumber()) {
            value = child.asText();
        } else {
            throw new InvoiceException(
                    "Invoice JSON field '" + qualified + "' must be text or a number");
        }
        if (value.isBlank()) {
            throw new InvoiceException(
                    "Invoice JSON is missing required field '" + qualified + "'");
        }
        return value;
    }

    private static String optionalText(JsonNode parent, String qualified) {
        var child = parent.get(childName(qualified));
        if (child == null || child.isNull()) {
            return "";
        }
        if (!child.isTextual()) {
            throw new InvoiceException("Invoice JSON field '" + qualified + "' must be text");
        }
        return child.asText().trim();
    }

    private static boolean optionalBoolean(JsonNode parent, String field, boolean defaultValue) {
        var child = parent.get(field);
        if (child == null || child.isNull()) {
            return defaultValue;
        }
        if (child.isBoolean()) {
            return child.booleanValue();
        }
        if (child.isTextual()) {
            var text = child.asText().trim();
            if ("true".equalsIgnoreCase(text)) {
                return true;
            }
            if ("false".equalsIgnoreCase(text)) {
                return false;
            }
        }
        throw new InvoiceException("Invoice JSON field '" + field + "' must be a boolean");
    }

    private static LocalDate requiredDate(JsonNode parent, String field) {
        var text = requiredScalar(parent, field);
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new InvoiceException(
                    "Invoice JSON field '" + field + "' must be an ISO date (yyyy-MM-dd)", e);
        }
    }

    private static BigDecimal requiredDecimal(JsonNode parent, String field, boolean allowZero) {
        var child = parent.get(field);
        if (child == null || child.isNull()) {
            throw new InvoiceException("Invoice JSON is missing required field '" + field + "'");
        }
        BigDecimal value;
        try {
            if (child.isNumber()) {
                value = child.decimalValue();
            } else if (child.isTextual()) {
                value = new BigDecimal(child.asText().trim());
            } else {
                throw new InvoiceException("Invoice JSON field '" + field + "' must be a number");
            }
        } catch (NumberFormatException e) {
            throw new InvoiceException("Invoice JSON field '" + field + "' must be a number", e);
        }
        if (value.signum() < 0 || (!allowZero && value.signum() == 0)) {
            throw new InvoiceException(
                    allowZero
                            ? "Invoice JSON field '" + field + "' must not be negative"
                            : "Invoice JSON field '" + field + "' must be greater than zero");
        }
        return value;
    }

    private static String childName(String qualified) {
        var dot = qualified.lastIndexOf('.');
        return dot == -1 ? qualified : qualified.substring(dot + 1);
    }
}
