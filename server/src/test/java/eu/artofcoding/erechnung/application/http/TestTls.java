package eu.artofcoding.erechnung.application.http;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

/**
 * The test certificate of {@code test-tls/} in the test resources. It is a fixture made only for
 * the tests. The client trusts that one certificate and no other.
 */
public final class TestTls {

    private TestTls() {
        throw new AssertionError();
    }

    /** The folder with {@code cert.pem} and {@code key.pem} of the fixture. */
    public static Path folder() {
        return Path.of("server/src/test/resources/test-tls").toAbsolutePath();
    }

    public static SSLContext server() throws Exception {
        return TlsCertificate.load(folder());
    }

    public static InvoiceHttpServer.Options options() throws Exception {
        return InvoiceHttpServer.Options.of(server());
    }

    /** Copies the fixture into {@code target}, as the entry point leaves it in a data folder. */
    public static void copyInto(Path target) throws Exception {
        Files.createDirectories(target);
        for (var name : new String[] {TlsCertificate.CERTIFICATE_FILE, TlsCertificate.KEY_FILE}) {
            Files.copy(folder().resolve(name), target.resolve(name));
        }
    }

    /** A client that trusts only the certificate of the fixture. */
    public static HttpClient client() throws Exception {
        var store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        try (InputStream in = Files.newInputStream(folder().resolve("cert.pem"))) {
            store.setCertificateEntry(
                    "test", CertificateFactory.getInstance("X.509").generateCertificate(in));
        }
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(store);
        var context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return HttpClient.newBuilder().sslContext(context).build();
    }
}
