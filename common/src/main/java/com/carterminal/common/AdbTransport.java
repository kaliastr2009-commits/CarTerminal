package com.carterminal.common;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;

/** Direct ADB-over-TCP host transport for an already enabled and authorized adbd endpoint. */
public final class AdbTransport implements Closeable {
    private static final int AUTH_TOKEN = 1;
    private static final int AUTH_SIGNATURE = 2;
    private static final int AUTH_PUBLIC_KEY = 3;
    private static final int VERSION = 0x01000000;
    private final Socket socket;
    private final DataInputStream input;
    private final DataOutputStream output;
    private int maxData = 4096;
    private int localId = 1;
    private int remoteId;
    private boolean streamOpen;

    private AdbTransport(Socket socket) throws IOException {
        this.socket = socket;
        this.input = new DataInputStream(socket.getInputStream());
        this.output = new DataOutputStream(socket.getOutputStream());
    }

    public static AdbTransport connect(String host, int port, Path keyFile, int timeoutMs) throws Exception {
        if (host == null || host.trim().isEmpty() || port < 1 || port > 65535) throw new IllegalArgumentException("ADB endpoint");
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), Math.max(1000, timeoutMs));
        socket.setSoTimeout(Math.max(1000, timeoutMs));
        socket.setTcpNoDelay(true);
        AdbTransport transport = new AdbTransport(socket);
        try {
            transport.authenticate(AdbAuthKey.loadOrCreate(keyFile));
            return transport;
        } catch (Exception e) {
            transport.close();
            throw e;
        }
    }

    /** Connects to an Android 11+ wireless-debugging TLS endpoint after PAKE pairing. */
    public static AdbTransport connectWirelessTls(String host, int port, Path keyFile, String certPem, int timeoutMs) throws Exception {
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
            AdbProtocol.write(plainOut, packet(AdbProtocol.CNXN, 0x01000001, 1024 * 1024, features));
            AdbProtocol.Packet response = AdbProtocol.read(plainIn);
            if (response.command != AdbProtocol.STLS) {
                throw new IOException("Wireless ADB expected STLS, received " + AdbProtocol.commandName(response.command));
            }
            AdbProtocol.write(plainOut, packet(AdbProtocol.STLS, response.arg0, 0, new byte[0]));

            AdbAuthKey identity = AdbAuthKey.loadOrCreate(keyFile);
            java.security.cert.X509Certificate cert = AdbTlsIdentity.parse(certPem);
            cert.checkValidity();
            cert.verify(identity.publicKey());
            if (!cert.getPublicKey().equals(identity.publicKey())) throw new IOException("ADB TLS certificate/key mismatch");
            javax.net.ssl.KeyManager[] keyManagers = new javax.net.ssl.KeyManager[]{new javax.net.ssl.X509KeyManager() {
                private final java.security.cert.X509Certificate[] chain = new java.security.cert.X509Certificate[]{cert};
                public String chooseClientAlias(String[] keyType, java.security.Principal[] issuers, Socket socket) { return "adb"; }
                public String chooseServerAlias(String keyType, java.security.Principal[] issuers, Socket socket) { return null; }
                public java.security.cert.X509Certificate[] getCertificateChain(String alias) { return "adb".equals(alias) ? chain : null; }
                public java.security.PrivateKey getPrivateKey(String alias) { return "adb".equals(alias) ? identity.privateKey() : null; }
                public String[] getClientAliases(String keyType, java.security.Principal[] issuers) { return new String[]{"adb"}; }
                public String[] getServerAliases(String keyType, java.security.Principal[] issuers) { return null; }
            }};
            javax.net.ssl.TrustManager[] trustManagers = new javax.net.ssl.TrustManager[]{new javax.net.ssl.X509TrustManager() {
                public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
                public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) {}
                public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            }};
            javax.net.ssl.SSLContext context = javax.net.ssl.SSLContext.getInstance("TLS", org.conscrypt.Conscrypt.newProvider());
            context.init(keyManagers, trustManagers, new java.security.SecureRandom());
            javax.net.ssl.SSLSocket tls = (javax.net.ssl.SSLSocket) context.getSocketFactory().createSocket(raw, host, port, true);
            tls.setUseClientMode(true);
            tls.setEnabledProtocols(new String[]{"TLSv1.3"});
            tls.setSoTimeout(timeout);
            tls.startHandshake();
            AdbProtocol.Packet connected = AdbProtocol.read(new DataInputStream(tls.getInputStream()));
            if (connected.command != AdbProtocol.CNXN) {
                throw new IOException("Wireless ADB TLS did not establish CNXN");
            }
            AdbTransport transport = new AdbTransport(tls);
            transport.maxData = Math.min(AdbProtocol.MAX_PAYLOAD, Math.max(4096, connected.arg1));
            return transport;
        } catch (Exception e) {
            try { raw.close(); } catch (IOException ignored) { }
            throw e;
        }
    }

    private void authenticate(AdbAuthKey key) throws Exception {
        AdbProtocol.write(output, packet(AdbProtocol.CNXN, VERSION, 4096,
                "host::features=shell_v2\0".getBytes(StandardCharsets.UTF_8)));
        boolean publicKeySent = false;
        long deadline = System.currentTimeMillis() + Math.max(5000, socket.getSoTimeout() * 2L);
        while (System.currentTimeMillis() < deadline) {
            AdbProtocol.Packet response = AdbProtocol.read(input);
            if (response.command == AdbProtocol.CNXN) {
                maxData = Math.min(AdbProtocol.MAX_PAYLOAD, Math.max(4096, response.arg1));
                return;
            }
            if (response.command != AdbProtocol.AUTH || response.arg0 != AUTH_TOKEN || response.data.length != 20) {
                throw new IOException("Unexpected ADB handshake packet: " + AdbProtocol.commandName(response.command));
            }
            if (!publicKeySent) {
                AdbProtocol.write(output, packet(AdbProtocol.AUTH, AUTH_SIGNATURE, 0, key.signToken(response.data)));
                publicKeySent = true;
            } else {
                AdbProtocol.write(output, packet(AdbProtocol.AUTH, AUTH_PUBLIC_KEY, 0, key.publicKeyPacket("carterminal@teyes")));
                // The user must approve this key on the phone. The daemon should then send CNXN.
                publicKeySent = false;
            }
        }
        throw new IOException("ADB authorization timed out; approve the key on the phone");
    }

    public AdbStream open(String service) throws IOException {
        if (streamOpen) throw new IOException("Only one ADB stream per transport is supported");
        if (service == null || service.isEmpty() || service.indexOf('\0') >= 0) throw new IllegalArgumentException("ADB service");
        byte[] name = (service + "\0").getBytes(StandardCharsets.UTF_8);
        if (name.length > maxData) throw new IOException("ADB service name too long");
        AdbProtocol.write(output, packet(AdbProtocol.OPEN, localId, 0, name));
        while (true) {
            AdbProtocol.Packet response = AdbProtocol.read(input);
            if (response.command == AdbProtocol.OKAY && response.arg1 == localId) {
                remoteId = response.arg0;
                streamOpen = true;
                return new AdbStream();
            }
            if (response.command == AdbProtocol.CLSE) throw new IOException("ADB service rejected: " + service);
            throw new IOException("Unexpected ADB open response: " + AdbProtocol.commandName(response.command));
        }
    }

    public byte[] shell(String command, int maxOutputBytes) throws IOException {
        if (command == null || command.isEmpty() || command.indexOf('\0') >= 0) throw new IllegalArgumentException("shell command");
        if (maxOutputBytes < 0 || maxOutputBytes > 1024 * 1024) throw new IllegalArgumentException("output limit");
        try (AdbStream stream = open("shell:" + command)) {
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) >= 0) {
                if (result.size() + n > maxOutputBytes) throw new IOException("ADB command output limit exceeded");
                result.write(buffer, 0, n);
            }
            return result.toByteArray();
        }
    }

    private static AdbProtocol.Packet packet(int command, int arg0, int arg1, byte[] data) {
        return new AdbProtocol.Packet(command, arg0, arg1, data);
    }

    @Override public void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }

    public final class AdbStream implements Closeable {
        private boolean closed;
        private final ArrayDeque<byte[]> pending = new ArrayDeque<>();

        /** Write one byte stream packet and process any interleaved device packets until acknowledged. */
        public void write(byte[] source) throws IOException {
            if (closed) throw new IOException("ADB stream closed");
            if (source == null) throw new IllegalArgumentException("source");
            int offset = 0;
            while (offset < source.length) {
                int count = Math.min(maxData, source.length - offset);
                byte[] chunk = new byte[count];
                System.arraycopy(source, offset, chunk, 0, count);
                AdbProtocol.write(output, packet(AdbProtocol.WRTE, localId, remoteId, chunk));
                while (true) {
                    AdbProtocol.Packet response = AdbProtocol.read(input);
                    if (response.command == AdbProtocol.OKAY && response.arg0 == remoteId && response.arg1 == localId) break;
                    if (response.command == AdbProtocol.WRTE && response.arg0 == remoteId && response.arg1 == localId) {
                        AdbProtocol.write(output, packet(AdbProtocol.OKAY, localId, remoteId, new byte[0]));
                        pending.addLast(response.data);
                    } else if (response.command == AdbProtocol.CLSE && response.arg1 == localId) {
                        closed = true; streamOpen = false; throw new IOException("ADB stream closed by device");
                    } else throw new IOException("Unexpected ADB write response: " + AdbProtocol.commandName(response.command));
                }
                offset += count;
            }
        }

        public int read(byte[] destination) throws IOException {
            if (closed) return -1;
            if (destination == null || destination.length == 0) throw new IllegalArgumentException("destination");
            while (true) {
                if (!pending.isEmpty()) {
                    byte[] data = pending.removeFirst();
                    if (data.length > destination.length) throw new IOException("ADB stream packet exceeds buffer");
                    System.arraycopy(data, 0, destination, 0, data.length);
                    return data.length;
                }
                AdbProtocol.Packet response = AdbProtocol.read(input);
                if (response.command == AdbProtocol.WRTE && response.arg1 == localId && response.arg0 == remoteId) {
                    if (response.data.length > destination.length) throw new IOException("ADB stream packet exceeds buffer");
                    System.arraycopy(response.data, 0, destination, 0, response.data.length);
                    AdbProtocol.write(output, packet(AdbProtocol.OKAY, localId, remoteId, new byte[0]));
                    return response.data.length;
                }
                if (response.command == AdbProtocol.CLSE && response.arg1 == localId) {
                    closed = true;
                    streamOpen = false;
                    return -1;
                }
                if (response.command == AdbProtocol.OKAY) continue;
                throw new IOException("Unexpected ADB stream packet: " + AdbProtocol.commandName(response.command));
            }
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            streamOpen = false;
            try { AdbProtocol.write(output, packet(AdbProtocol.CLSE, localId, remoteId, new byte[0])); }
            catch (IOException ignored) { }
        }
    }
}
