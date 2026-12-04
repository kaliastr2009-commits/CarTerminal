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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Semaphore;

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

    static AdbTransport fromAuthenticatedSocket(Socket socket, int negotiatedMaxData) throws IOException {
        if (socket == null || negotiatedMaxData < 4096 || negotiatedMaxData > AdbProtocol.MAX_PAYLOAD) {
            throw new IllegalArgumentException("ADB negotiated transport parameters");
        }
        AdbTransport transport = new AdbTransport(socket);
        transport.maxData = negotiatedMaxData;
        return transport;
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
        private final ArrayBlockingQueue<AdbProtocol.Packet> incoming = new ArrayBlockingQueue<>(8);
        private final Semaphore writeAck = new Semaphore(0);
        private volatile boolean closed;
        private volatile IOException readerFailure;

        private AdbStream() {
            Thread reader = new Thread(this::readPackets, "carterminal-adb-stream-reader");
            reader.setDaemon(true);
            reader.start();
        }

        // A single reader owns the transport input. This lets control-channel WRTE packets
        // and acknowledgements for our WRTE packets arrive concurrently without stealing.
        private void readPackets() {
            try {
                while (!closed) {
                    AdbProtocol.Packet p = AdbProtocol.read(input);
                    if (p.command == AdbProtocol.OKAY && p.arg0 == remoteId && p.arg1 == localId) {
                        writeAck.release();
                    } else if (p.command == AdbProtocol.WRTE && p.arg0 == remoteId && p.arg1 == localId) {
                        incoming.put(p);
                    } else if (p.command == AdbProtocol.CLSE && p.arg1 == localId) {
                        closed = true;
                        incoming.offer(packet(AdbProtocol.CLSE, remoteId, localId, new byte[0]));
                        writeAck.release();
                        break;
                    } else if (p.command != AdbProtocol.OKAY) {
                        throw new IOException("Unexpected ADB stream packet: " + AdbProtocol.commandName(p.command));
                    }
                }
            } catch (Exception e) {
                if (!closed) readerFailure = e instanceof IOException ? (IOException)e : new IOException(e);
                closed = true;
                incoming.clear();
                incoming.offer(packet(AdbProtocol.CLSE, remoteId, localId, new byte[0]));
                writeAck.release();
            }
        }

        public synchronized void write(byte[] source) throws IOException {
            if (closed) throw streamError();
            if (source == null) throw new IllegalArgumentException("source");
            int offset = 0;
            while (offset < source.length) {
                if (closed) throw streamError();
                int count = Math.min(maxData, source.length - offset);
                byte[] chunk = new byte[count];
                System.arraycopy(source, offset, chunk, 0, count);
                AdbProtocol.write(output, packet(AdbProtocol.WRTE, localId, remoteId, chunk));
                try { writeAck.acquire(); }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("ADB write interrupted", e); }
                if (closed) throw streamError();
                offset += count;
            }
        }

        public int read(byte[] destination) throws IOException {
            if (destination == null || destination.length == 0) throw new IllegalArgumentException("destination");
            if (closed && incoming.isEmpty()) { if (readerFailure != null) throw readerFailure; return -1; }
            final AdbProtocol.Packet p;
            try { p = incoming.take(); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IOException("ADB read interrupted", e); }
            if (p.command == AdbProtocol.CLSE) { if (readerFailure != null) throw readerFailure; return -1; }
            if (p.data.length > destination.length) throw new IOException("ADB stream packet exceeds buffer");
            System.arraycopy(p.data, 0, destination, 0, p.data.length);
            AdbProtocol.write(output, packet(AdbProtocol.OKAY, localId, remoteId, new byte[0]));
            return p.data.length;
        }

        private IOException streamError() { return readerFailure != null ? readerFailure : new IOException("ADB stream closed by device"); }
        @Override public void close() {
            if (closed) return;
            closed = true;
            streamOpen = false;
            incoming.offer(packet(AdbProtocol.CLSE, remoteId, localId, new byte[0]));
            try { AdbProtocol.write(output, packet(AdbProtocol.CLSE, localId, remoteId, new byte[0])); }
            catch (IOException ignored) { }
        }
    }
}
