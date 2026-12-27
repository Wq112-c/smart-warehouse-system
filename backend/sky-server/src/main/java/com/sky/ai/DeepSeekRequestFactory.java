package com.sky.ai;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

/** 仅为模型服务使用 Windows 受信任根证书，保留 HTTPS 主机名和证书链校验。 */
public final class DeepSeekRequestFactory extends SimpleClientHttpRequestFactory {
    private static final class WindowsTrust {
        static final SSLSocketFactory SOCKETS = load();

        private static SSLSocketFactory load() {
            try {
                KeyStore roots = KeyStore.getInstance("Windows-ROOT");
                roots.load(null, null);
                TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                trust.init(roots);
                SSLContext context = SSLContext.getInstance("TLS");
                context.init(null, trust.getTrustManagers(), null);
                return context.getSocketFactory();
            } catch (GeneralSecurityException | IOException e) {
                java.util.logging.Logger.getLogger(DeepSeekRequestFactory.class.getName())
                        .warning("无法加载 Windows 证书库，使用 JVM 默认信任库");
                return HttpsURLConnection.getDefaultSSLSocketFactory();
            }
        }
    }

    @Override
    protected void prepareConnection(HttpURLConnection connection, String method) throws IOException {
        super.prepareConnection(connection, method);
        if (connection instanceof HttpsURLConnection && System.getProperty("os.name", "").startsWith("Windows")
                && System.getProperty("javax.net.ssl.trustStore") == null
                && System.getProperty("javax.net.ssl.trustStoreType") == null) {
            ((HttpsURLConnection) connection).setSSLSocketFactory(WindowsTrust.SOCKETS);
        }
    }
}
