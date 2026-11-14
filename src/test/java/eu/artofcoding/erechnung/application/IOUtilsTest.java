package eu.artofcoding.erechnung.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        Path expected = Path.of(".gitignore.xml");
        assertEquals(expected, IOUtils.changeExtension(input, "xml"));
    }

    @Test
    @DisplayName("a dotfile keeps its name when the extension is added")
    void should_keep_dotfile_name_when_extension_is_added() {
        assertEquals(Path.of(".gitignore.xml"), IOUtils.changeExtension(Path.of(".gitignore"), "xml"));
    }

    @Test
    @DisplayName("a path with no file name is rejected")
    void should_reject_when_path_has_no_file_name() {
        var error = assertThrows(IllegalArgumentException.class, () -> IOUtils.changeExtension(Path.of("/"), "xml"));

        assertTrue(error.getMessage().contains("no file name"));
        assertThrows(IllegalArgumentException.class, () -> IOUtils.changeExtension(Path.of("."), "xml"));
    }
}
