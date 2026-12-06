package eu.artofcoding.erechnung.application.http;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Compares the header {@code Authorization: Bearer <token>} with the token in constant time. */
final class BearerToken {

    private static final String PREFIX = "Bearer ";

    private final byte[] expected;

    BearerToken(String token) {
        this.expected = token.getBytes(StandardCharsets.UTF_8);
    }

    boolean accepts(String authorization) {
        if (authorization == null || !authorization.startsWith(PREFIX)) {
            return false;
        }
        var given = authorization.substring(PREFIX.length()).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, given);
    }
}
