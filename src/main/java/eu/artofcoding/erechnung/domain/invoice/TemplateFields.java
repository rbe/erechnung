package eu.artofcoding.erechnung.domain.invoice;

/**
 * Placeholder and JSON names for an invoice produced from a Writer template.
 * <p>
 * In the {@code .odt} template each value is written as {@code ${name}}. Line
 * placeholders ({@code line.*}) must sit together in one {@code table:table-row};
 * that row is repeated once per invoice line.
 * <p>
 * {@code line.tax} is the line amount rounded to cents. {@code taxTotal} is the
 * tax summed per VAT rate, which is the amount written into the ZUGFeRD XML.
 * Those two figures can differ by a cent when several lines share a rate.
 */
public final class TemplateFields {

    public static final String INVOICE_NUMBER = "invoiceNumber";
    public static final String ISSUE_DATE = "issueDate";
    public static final String DUE_DATE = "dueDate";
    public static final String DELIVERY_PERIOD_START = "deliveryPeriodStart";
    public static final String DELIVERY_PERIOD_END = "deliveryPeriodEnd";
    public static final String CURRENCY = "currency";

    public static final String SELLER = "seller";
    public static final String BUYER = "buyer";
    public static final String LINES = "lines";
    public static final String TOTALS = "totals";

    public static final String NAME = "name";
    public static final String ADDRESS = "address";
    public static final String ZIP = "zip";
    public static final String CITY = "city";
    public static final String COUNTRY = "country";
    public static final String CONTACT = "contact";
    public static final String CONTACT_NAME = "contactName";
    public static final String EMAIL = "email";
    public static final String TAX_ID = "taxId";
    public static final String VAT_ID = "vatId";
    public static final String IBAN = "iban";
    public static final String BIC = "bic";
    public static final String SMALL_BUSINESS = "smallBusiness";
    public static final String ID = "id";

    public static final String QUANTITY = "quantity";
    public static final String DESCRIPTION = "description";
    public static final String UNIT_PRICE = "unitPrice";
    public static final String VAT_PERCENT = "vatPercent";

    public static final String NET = "net";
    public static final String TAX = "tax";
    public static final String GROSS = "gross";

    public static final String SELLER_NAME = "seller.name";
    public static final String SELLER_ADDRESS = "seller.address";
    public static final String SELLER_ZIP = "seller.zip";
    public static final String SELLER_CITY = "seller.city";
    public static final String SELLER_COUNTRY = "seller.country";
    public static final String SELLER_CONTACT = "seller.contact";
    public static final String SELLER_TAX_ID = "seller.taxId";
    public static final String SELLER_VAT_ID = "seller.vatId";
    public static final String SELLER_IBAN = "seller.iban";
    public static final String SELLER_BIC = "seller.bic";
    public static final String SELLER_SMALL_BUSINESS = "seller.smallBusiness";

    public static final String BUYER_ID = "buyer.id";
    public static final String BUYER_NAME = "buyer.name";
    public static final String BUYER_ADDRESS = "buyer.address";
    public static final String BUYER_ZIP = "buyer.zip";
    public static final String BUYER_CITY = "buyer.city";
    public static final String BUYER_COUNTRY = "buyer.country";
    public static final String BUYER_CONTACT_NAME = "buyer.contactName";
    public static final String BUYER_EMAIL = "buyer.email";

    public static final String NET_TOTAL = "netTotal";
    public static final String TAX_TOTAL = "taxTotal";
    public static final String GROSS_TOTAL = "grossTotal";

    public static final String LINE_QUANTITY = "line.quantity";
    public static final String LINE_NAME = "line.name";
    public static final String LINE_DESCRIPTION = "line.description";
    public static final String LINE_UNIT_PRICE = "line.unitPrice";
    public static final String LINE_VAT_PERCENT = "line.vatPercent";
    public static final String LINE_NET = "line.net";
    public static final String LINE_TAX = "line.tax";
    public static final String LINE_GROSS = "line.gross";

    public static final String DEFAULT_CURRENCY = "EUR";

    private TemplateFields() {
        throw new AssertionError();
    }

    /**
     * @param field a placeholder name such as {@link #INVOICE_NUMBER}
     * @return the token written in the Writer template, for example {@code ${invoiceNumber}}
     */
    public static String placeholder(String field) {
        return "${" + field + "}";
    }

}
