package com.carterminal.common;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;

/** Small allow-listed remote actions carried inside the authenticated session. */
public final class RemoteControl {
    private static final int MAGIC = 0x43544331; // CTC1
    private static final int TEXT_MAGIC = 0x43545831; // CTX1
    private static final int MAX_TEXT_BYTES = 512;
    public static final int BACK = 1;
    public static final int HOME = 2;
    public static final int RECENTS = 3;
    public static final int NOTIFICATIONS = 4;
    public static final int QUICK_SETTINGS = 5;
    public static final int VOLUME_UP = 6;
    public static final int VOLUME_DOWN = 7;
    public static final int MUTE = 8;

    private RemoteControl() {}

    public static byte[] encode(int action) throws IOException {
        validate(action);
        return ByteBuffer.allocate(8).putInt(MAGIC).putInt(action).array();
    }

    public static boolean isCommand(byte[] data) {
        return data != null && data.length == 8 && ByteBuffer.wrap(data).getInt() == MAGIC;
    }

    public static int decode(byte[] data) throws IOException {
        if (!isCommand(data)) throw new IOException("control command");
        int action = ByteBuffer.wrap(data).getInt(4);
        validate(action);
        return action;
    }

    public static byte[] encodeText(String text) throws IOException {
        if (text == null || text.isEmpty()) throw new IOException("empty text");
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        if (utf8.length > MAX_TEXT_BYTES) throw new IOException("text too long");
        return ByteBuffer.allocate(8 + utf8.length).putInt(TEXT_MAGIC).putInt(utf8.length).put(utf8).array();
    }

    public static boolean isText(byte[] data) {
        if (data == null || data.length < 9 || data.length > 8 + MAX_TEXT_BYTES) return false;
        ByteBuffer buffer = ByteBuffer.wrap(data);
        int magic = buffer.getInt();
        int length = buffer.getInt();
        return magic == TEXT_MAGIC && length > 0 && length == buffer.remaining();
    }

    public static String decodeText(byte[] data) throws IOException {
        if (!isText(data)) throw new IOException("text command");
        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.getInt();
        int length = buffer.getInt();
        if (length != buffer.remaining()) throw new IOException("text length");
        byte[] utf8 = new byte[length];
        buffer.get(utf8);
        return new String(utf8, StandardCharsets.UTF_8);
    }

    private static void validate(int action) throws IOException {
        if (action < BACK || action > MUTE) throw new IOException("unsupported control action");
    }
}
