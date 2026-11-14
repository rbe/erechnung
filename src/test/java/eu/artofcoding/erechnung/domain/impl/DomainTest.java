package eu.artofcoding.erechnung.domain.impl;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DomainTest {

    @Test
    void testOutboundInvoicePdfPath_PathTraversal_ThrowsException() throws Exception {
        Method method = Domain.class.getDeclaredMethod("outboundInvoicePdfPath", String.class, String.class);
        method.setAccessible(true);

        String[] maliciousInputs = {
            null,
            "../../../etc/passwd",
            "..\\..\\windows\\system32",
            "/absolute/path",
            "C:\\absolute\\path",
            "valid_part/../invalid_part",
            "valid_part\\..\\invalid_part",
            "invoice.pdf",
            "invoice*",
            "invoice?",
            "invoice:",
            "invoice|",
            "invoice<",
            "invoice>",
            "invoice\"",
            "invoiceId with spaces",
            "invoiceId\nnewline",
            "invoiceId\0nullbyte"
        };

        for (String input : maliciousInputs) {
            InvocationTargetException exception = assertThrows(InvocationTargetException.class, () -> {
                method.invoke(null, "1", input);
            });
            assertEquals(IllegalArgumentException.class, exception.getCause().getClass());
            assertEquals("Invalid invoiceId: Potential path traversal attempt", exception.getCause().getMessage());
        }
    }
}
