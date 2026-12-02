package com.carterminal.common;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;

/** ADB transport packet framing (protocol v1); auth and stream multiplexing live above this layer. */
public final class AdbProtocol {
    public static final int CNXN = command("CNXN");
    public static final int AUTH = command("AUTH");
    public static final int STLS = command("STLS");
    public static final int OPEN = command("OPEN");
    public static final int OKAY = command("OKAY");
    public static final int CLSE = command("CLSE");
    public static final int WRTE = command("WRTE");
    public static final int MAX_PAYLOAD = 1024 * 1024;
    private static final int HEADER_SIZE = 24;

    public static final class Packet {
        public final int command;
        public final int arg0;
        public final int arg1;
        public final byte[] data;

        public Packet(int command, int arg0, int arg1, byte[] data) {
            if (data == null || data.length > MAX_PAYLOAD) throw new IllegalArgumentException("ADB payload size");
            this.command = command;
            this.arg0 = arg0;
            this.arg1 = arg1;
            this.data = data.clone();
        }
    }

    private AdbProtocol() {}

    public static int command(String text) {
        if (text == null || text.length() != 4) throw new IllegalArgumentException("ADB command must have 4 chars");
        return (text.charAt(0) & 255) | ((text.charAt(1) & 255) << 8)
                | ((text.charAt(2) & 255) << 16) | ((text.charAt(3) & 255) << 24);
    }

    public static String commandName(int command) {
        return new String(new char[]{(char) (command & 255), (char) ((command >>> 8) & 255),
                (char) ((command >>> 16) & 255), (char) ((command >>> 24) & 255)});
    }

    public static void write(DataOutputStream out, Packet packet) throws IOException {
        byte[] data = packet.data;
        writeIntLe(out, packet.command);
        writeIntLe(out, packet.arg0);
        writeIntLe(out, packet.arg1);
        writeIntLe(out, data.length);
        writeIntLe(out, checksum(data));
        writeIntLe(out, packet.command ^ 0xffffffff);
        out.write(data);
        out.flush();
    }

    public static Packet read(DataInputStream in) throws IOException {
        int command = readIntLe(in);
        int arg0 = readIntLe(in);
        int arg1 = readIntLe(in);
        int length = readIntLe(in);
        int checksum = readIntLe(in);
        int magic = readIntLe(in);
        if (magic != (command ^ 0xffffffff)) throw new IOException("ADB command magic");
        if (length < 0 || length > MAX_PAYLOAD) throw new IOException("ADB payload length");
        byte[] data = new byte[length];
        in.readFully(data);
        if (checksum(data) != checksum) throw new IOException("ADB payload checksum");
        return new Packet(command, arg0, arg1, data);
    }

    private static int checksum(byte[] data) {
        int sum = 0;
        for (byte b : data) sum += b & 255;
        return sum;
    }

    private static int readIntLe(DataInputStream in) throws IOException {
        int b0 = in.read();
        if (b0 < 0) throw new EOFException();
        int b1 = in.readUnsignedByte();
        int b2 = in.readUnsignedByte();
        int b3 = in.readUnsignedByte();
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    private static void writeIntLe(DataOutputStream out, int value) throws IOException {
        out.writeByte(value);
        out.writeByte(value >>> 8);
        out.writeByte(value >>> 16);
        out.writeByte(value >>> 24);
    }
}
