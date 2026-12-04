package com.carterminal.common;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.Principal;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509KeyManager;
import javax.net.ssl.X509TrustManager;

/** TLS 1.3 transport for an already paired Android 11+ Wireless Debugging endpoint. */
public final class AdbWirelessTransport {
    private AdbWirelessTransport() {}

    public static AdbTransport connect(String host, int port, Path keyFile, String certPem, int timeoutMs) throws Exception {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535 || certPem == null || certPem.isEmpty()) {
            throw new IllegalArgumentException("ADB TLS endpoint/identity");
        }
        Socket raw = new Socket();
        try {
            int timeout = Math.max(1000, timeoutMs);
            raw.connect(new InetSocketAddress(host, port), timeout);
            raw.setSoTimeout(timeout);
            raw.setTcpNoDelay(true);
            DataInputStream plainIn = new DataInputStream(raw.getInputStream());
            DataOutputStream plainOut = new DataOutputStream(raw.getOutputStream());
            byte[] features = "host::features=shell_v2,cmd,stat_v2,ls_v2,fixed_push_mkdir,apex,abb,abb_exec,sendrecv_v2\0"
                    .getBytes(StandardCharsets.UTF_8);
            AdbProtocol.write(plainOut, new AdbProtocol.Packet(AdbProtocol.CNXN, 0x01000001, 1024 * 1024, features));
            AdbProtocol.Packet response = AdbProtocol.read(plainIn);
            if (response.command != AdbProtocol.STLS) {
                throw new IOException("Wireless ADB expected STLS, received " + AdbProtocol.commandName(response.command));
            }
            AdbProtocol.write(plainOut, new AdbProtocol.Packet(AdbProtocol.STLS, response.arg0, 0, new byte[0]));

            AdbAuthKey identity = AdbAuthKey.loadOrCreate(keyFile);
            X509Certificate cert = AdbTlsIdentity.parse(certPem);
            cert.checkValidity();
            cert.verify(identity.publicKey());
            if (!cert.getPublicKey().equals(identity.publicKey())) throw new IOException("ADB TLS certificate/key mismatch");
            KeyManager[] keyManagers = new KeyManager[]{new X509KeyManager() {
                private final X509Certificate[] chain = new X509Certificate[]{cert};
                public String chooseClientAlias(String[] keyType, Principal[] issuers, Socket socket) { return "adb"; }
                public String chooseServerAlias(String keyType, Principal[] issuers, Socket socket) { return null; }
                public X509Certificate[] getCertificateChain(String alias) { return "adb".equals(alias) ? chain : null; }
                public java.security.PrivateKey getPrivateKey(String alias) { return "adb".equals(alias) ? identity.privateKey() : null; }
                public String[] getClientAliases(String keyType, Principal[] issuers) { return new String[]{"adb"}; }
                public String[] getServerAliases(String keyType, Principal[] issuers) { return null; }
            }};
            TrustManager[] trustManagers = new TrustManager[]{new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] chain, String authType) {}
                public void checkServerTrusted(X509Certificate[] chain, String authType) {}
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }};
            SSLContext context = SSLContext.getInstance("TLS", org.conscrypt.Conscrypt.newProvider());
            context.init(keyManagers, trustManagers, new SecureRandom());
            SSLSocket tls = (SSLSocket) context.getSocketFactory().createSocket(raw, host, port, true);
            tls.setUseClientMode(true);
            tls.setEnabledProtocols(new String[]{"TLSv1.3"});
            tls.setSoTimeout(timeout);
            tls.startHandshake();
            AdbProtocol.Packet connected = AdbProtocol.read(new DataInputStream(tls.getInputStream()));
            if (connected.command != AdbProtocol.CNXN) throw new IOException("Wireless ADB TLS did not establish CNXN");
            return AdbTransport.fromAuthenticatedSocket(tls, Math.min(AdbProtocol.MAX_PAYLOAD, Math.max(4096, connected.arg1)));
        } catch (Exception e) {
            try { raw.close(); } catch (IOException ignored) { }
            throw e;
        }
    }
}
