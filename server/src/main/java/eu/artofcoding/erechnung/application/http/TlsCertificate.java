package eu.artofcoding.erechnung.application.http;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;

/**
 * The certificate and the private key of the HTTPS server (docs/adr/ADR-0010.md rule 4). The folder
 * holds {@code cert.pem} and {@code key.pem}, both PEM, the key as PKCS#8. The container entry
 * point writes a new self-signed certificate when a file is missing or the certificate has expired.
 * This class only loads the files and refuses to start the server without them.
 */
public final class TlsCertificate {

    public static final String CERTIFICATE_FILE = "cert.pem";

    public static final String KEY_FILE = "key.pem";

    private static final String[] KEY_ALGORITHMS = {"RSA", "EC", "Ed25519"};

    private TlsCertificate() {
        throw new AssertionError();
    }

    /** Builds the server context from {@code cert.pem} and {@code key.pem} in {@code folder}. */
    public static SSLContext load(Path folder) throws IOException {
        var certificateFile = folder.resolve(CERTIFICATE_FILE);
        var keyFile = folder.resolve(KEY_FILE);
        if (!Files.isRegularFile(certificateFile) || !Files.isRegularFile(keyFile)) {
            throw new IOException(
                    "TLS needs the files "
                            + CERTIFICATE_FILE
                            + " and "
                            + KEY_FILE
                            + " in "
                            + folder);
        }
        try {
            var certificate = certificate(certificateFile);
            certificate.checkValidity();
            return contextOf(certificate, privateKey(keyFile));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IOException("The TLS files in " + folder + " are not usable: " + e, e);
        }
    }

    private static X509Certificate certificate(Path file)
            throws IOException, GeneralSecurityException {
        try (InputStream in = Files.newInputStream(file)) {
            return (X509Certificate)
                    CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }

    private static PrivateKey privateKey(Path file) throws IOException, GeneralSecurityException {
        var pem = Files.readString(file, StandardCharsets.US_ASCII);
        var base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
        if (base64.isEmpty() || !pem.contains("-----BEGIN PRIVATE KEY-----")) {
            throw new GeneralSecurityException("the key is not a PKCS#8 PEM file");
        }
        var spec = new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64));
        var failure = new GeneralSecurityException("the key algorithm is not RSA, EC, or Ed25519");
        for (var algorithm : KEY_ALGORITHMS) {
            try {
                return KeyFactory.getInstance(algorithm).generatePrivate(spec);
            } catch (GeneralSecurityException e) {
                failure.addSuppressed(e);
            }
        }
        throw failure;
    }

    private static SSLContext contextOf(X509Certificate certificate, PrivateKey key)
            throws GeneralSecurityException, IOException {
        var password = randomPassword();
        var store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry(
                "server", key, password, new java.security.cert.Certificate[] {certificate});
        var managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(store, password);
        var context = SSLContext.getInstance("TLS");
        context.init(managers.getKeyManagers(), null, null);
        return context;
    }

    private static char[] randomPassword() {
        var bytes = new byte[18];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes).toCharArray();
    }
}
