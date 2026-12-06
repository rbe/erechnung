package eu.artofcoding.erechnung.application.http;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Set;

/**
 * The token file of rule 5 of the OrgMe contract (docs/adr/ADR-0010.md rule 3). A missing file gets
 * a new token with mode 0600. An existing file that another user can read or write stops the start.
 */
public final class TokenFile {

    private static final int TOKEN_BYTES = 32;

    private static final Set<PosixFilePermission> OWNER_ONLY =
            PosixFilePermissions.fromString("rw-------");

    private static final Set<PosixFilePermission> OTHER_ACCESS =
            Set.of(
                    PosixFilePermission.GROUP_READ,
                    PosixFilePermission.GROUP_WRITE,
                    PosixFilePermission.OTHERS_READ,
                    PosixFilePermission.OTHERS_WRITE);

    private TokenFile() {
        throw new AssertionError();
    }

    /**
     * @return the token of {@code file}, without the line feed at its end
     * @throws IllegalStateException when the file is open to other users or holds no token
     */
    public static String loadOrCreate(Path file) throws IOException {
        if (!Files.exists(file)) {
            createWithNewToken(file);
        }
        refuseOpenFile(file);
        var token = Files.readString(file, StandardCharsets.UTF_8).strip();
        if (token.isEmpty()) {
            throw new IllegalStateException("The token file " + file + " holds no token.");
        }
        return token;
    }

    private static void createWithNewToken(Path file) throws IOException {
        var bytes = new byte[TOKEN_BYTES];
        new SecureRandom().nextBytes(bytes);
        var text = HexFormat.of().formatHex(bytes) + "\n";
        try {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
        } catch (FileAlreadyExistsException e) {
            return;
        }
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private static void refuseOpenFile(Path file) throws IOException {
        var permissions = Files.getPosixFilePermissions(file);
        for (var permission : permissions) {
            if (OTHER_ACCESS.contains(permission)) {
                throw new IllegalStateException(
                        "The token file "
                                + file
                                + " is open to other users. Set its mode to 0600.");
            }
        }
    }
}
