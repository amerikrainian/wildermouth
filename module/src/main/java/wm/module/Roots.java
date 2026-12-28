package wm.module;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collections;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import wm.contracts.WmLog;

/**
 * The certificate authorities the mod's own requests trust. The game's bundled Java 8 knows those of 2016, without
 * the Let's Encrypt root GitHub's certificate leads to; to its list are added those of Windows, and that root itself,
 * as Windows installs a root only once something has needed it. Certificates are checked as strictly as ever.
 */
final class Roots {
    private static final String LETS_ENCRYPT = "/certs/isrg-root-x1.pem";

    private Roots() {
    }

    static SSLSocketFactory sockets() throws GeneralSecurityException, IOException {
        KeyStore all = KeyStore.getInstance(KeyStore.getDefaultType());
        all.load(null, null);
        for (TrustManager m : managers(null)) {
            if (m instanceof X509TrustManager) {
                for (X509Certificate c : ((X509TrustManager) m).getAcceptedIssuers()) {
                    add(all, c);
                }
            }
        }
        try {
            KeyStore windows = KeyStore.getInstance("Windows-ROOT");
            windows.load(null, null);
            for (String alias : Collections.list(windows.aliases())) {
                add(all, windows.getCertificate(alias));
            }
        } catch (GeneralSecurityException | IOException e) {
            WmLog.error("cannot read the certificate authorities of Windows", e);
        }
        try (InputStream in = Roots.class.getResourceAsStream(LETS_ENCRYPT)) {
            if (in == null) {
                throw new IOException("missing resource " + LETS_ENCRYPT);
            }
            add(all, CertificateFactory.getInstance("X.509").generateCertificate(in));
        }
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, managers(all), null);
        return context.getSocketFactory();
    }

    // Those of the store; null stands for Java's own.
    private static TrustManager[] managers(KeyStore store) throws GeneralSecurityException {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(store);
        return f.getTrustManagers();
    }

    private static void add(KeyStore all, Certificate c) throws GeneralSecurityException {
        if (c != null) {
            all.setCertificateEntry("root" + all.size(), c);
        }
    }
}
