package eu.artofcoding.erechnung.application;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.assertEquals;

class IOUtilsTest {

    @Test
    void shouldChangeExtensionOfFileWithExtension() {
        Path input = Path.of("test.pdf");
        Path expected = Path.of("test.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    void shouldAddExtensionToFileWithoutExtension() {
        Path input = Path.of("test");
        Path expected = Path.of("test.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    void shouldChangeExtensionOfFileWithMultipleDots() {
        Path input = Path.of("test.tar.gz");
        Path expected = Path.of("test.tar.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    void shouldPreserveDirectoryWhenChangingExtension() {
        Path input = Path.of("some/dir/test.pdf");
        Path expected = Path.of("some/dir/test.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    void shouldHandleHiddenFile() {
        Path input = Path.of(".gitignore");
        Path expected = Path.of(".xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    void shouldHandleDotFile() {
        Path input = Path.of(".");
        Path expected = Path.of(".xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }
}
