package eu.artofcoding.erechnung.domain.impl;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import java.nio.file.Path;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;

class DomainTest {

    @Test
    void testOutboundInvoicePdfPath_PathTraversal_ThrowsException() throws Exception {
        Method method = Domain.class.getDeclaredMethod("outboundInvoicePdfPath", String.class);
        method.setAccessible(true);

        String[] maliciousInputs = {
            "../../../etc/passwd",
            "..\\..\\windows\\system32",
            "/absolute/path",
            "C:\\absolute\\path",
            "valid_part/../invalid_part",
            "valid_part\\..\\invalid_part"
        };

        for (String input : maliciousInputs) {
            InvocationTargetException exception = assertThrows(InvocationTargetException.class, () -> {
                method.invoke(null, input);
            });
            assertEquals(IllegalArgumentException.class, exception.getCause().getClass());
            assertEquals("Invalid invoiceId: Potential path traversal attempt", exception.getCause().getMessage());
        }
    }
}
