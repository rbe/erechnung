package eu.artofcoding.erechnung.domain.zugferd;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mustangproject.Invoice;
import org.mustangproject.Item;
import org.mustangproject.ZUGFeRD.IZUGFeRDExportableItem;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;

import java.math.BigDecimal;
import java.nio.file.Path;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InboundInvoiceTest {

    @Mock
    private ZUGFeRDImporter zugferdImporter;

    @Mock
    private Invoice invoice;

    @Test
    void checkZugferdInvoice_matches() throws Exception {
        // Arrange
        when(zugferdImporter.canParse()).thenReturn(true);
        when(zugferdImporter.extractInvoice()).thenReturn(invoice);

        when(zugferdImporter.getTaxBasisTotalAmount()).thenReturn("100.00");
        when(zugferdImporter.getTaxTotalAmount()).thenReturn("19.00");
        when(zugferdImporter.getAmount()).thenReturn("119.00");

        var item = mock(Item.class);
        when(item.getLineTotalAmount()).thenReturn(new BigDecimal("100.00"));
        when(item.getTax()).thenReturn(new BigDecimal("19.00"));

        when(invoice.getZFItems()).thenReturn(new IZUGFeRDExportableItem[]{item});

        var inboundInvoice = new InboundInvoice(Path.of("dummy.pdf")) {
            @Override
            protected void initImporter() {
                this.zugferdImporter = InboundInvoiceTest.this.zugferdImporter;
            }
        };

        // Act
        inboundInvoice.checkZugferdInvoice();

        // Assert
        verify(zugferdImporter).extractInvoice();
    }

    @Test
    void checkZugferdInvoice_mismatch() throws Exception {
        // Arrange
        when(zugferdImporter.canParse()).thenReturn(true);
        when(zugferdImporter.extractInvoice()).thenReturn(invoice);

        when(zugferdImporter.getTaxBasisTotalAmount()).thenReturn("100.00");
        when(zugferdImporter.getTaxTotalAmount()).thenReturn("19.00");
        when(zugferdImporter.getAmount()).thenReturn("120.00"); // Mismatch

        var item = mock(Item.class);
        when(item.getLineTotalAmount()).thenReturn(new BigDecimal("100.00"));
        when(item.getTax()).thenReturn(new BigDecimal("19.00"));

        when(invoice.getZFItems()).thenReturn(new IZUGFeRDExportableItem[]{item});

        var inboundInvoice = new InboundInvoice(Path.of("dummy.pdf")) {
            @Override
            protected void initImporter() {
                this.zugferdImporter = InboundInvoiceTest.this.zugferdImporter;
            }
        };

        // Act
        inboundInvoice.checkZugferdInvoice();

        // Assert
        verify(zugferdImporter).extractInvoice();
    }

}
