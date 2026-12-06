package eu.artofcoding.erechnung.application.http;

// id: ADR-0010

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TokenFileTest {

    @TempDir Path folder;

    @Test
    @DisplayName("a missing token file gets 64 hexadecimal characters, a line feed, and mode 0600")
    void should_write_a_new_token_with_mode_0600_when_the_file_is_missing() throws Exception {
        var file = folder.resolve("token");
        var token = TokenFile.loadOrCreate(file);

        assertTrue(token.matches("[0-9a-f]{64}"), token.length() + " characters");
        assertEquals(token + "\n", Files.readString(file));
        assertEquals(
                "rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        assertEquals(token, TokenFile.loadOrCreate(file));
    }

    @Test
    @DisplayName("a token file that other users can read stops the start and names the mode")
    void should_refuse_a_token_file_when_other_users_can_read_it() throws Exception {
        var file = folder.resolve("token");
        Files.writeString(file, "c".repeat(64) + "\n");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"));

        var failure = assertThrows(IllegalStateException.class, () -> TokenFile.loadOrCreate(file));
        assertTrue(failure.getMessage().contains("0600"));
        assertTrue(failure.getMessage().contains(file.toString()));
    }

    @Test
    @DisplayName("the bearer check accepts only the exact token")
    void should_accept_only_the_exact_token_when_a_header_is_checked() {
        var bearer = new BearerToken("d".repeat(64));

        assertTrue(bearer.accepts("Bearer " + "d".repeat(64)));
        assertEquals(false, bearer.accepts("Bearer " + "d".repeat(63)));
        assertEquals(false, bearer.accepts("Basic " + "d".repeat(64)));
        assertEquals(false, bearer.accepts(null));
    }
}
