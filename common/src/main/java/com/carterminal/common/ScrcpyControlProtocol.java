package com.carterminal.common;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Encoder for the binary control messages used by the pinned Scrcpy Android server. */
public final class ScrcpyControlProtocol {
    private static final int TYPE_KEYCODE = 0;
    private static final int TYPE_TOUCH = 2;
    private static final int TYPE_TEXT = 1;
    private static final int TYPE_SET_CLIPBOARD = 9;
    private static final int TYPE_SET_DISPLAY_POWER = 10;
    private static final int MAX_CLIPBOARD_BYTES = 262144;
    public static final int ACTION_DOWN = 0;
    public static final int ACTION_UP = 1;
    public static final int ACTION_MOVE = 2;

    private ScrcpyControlProtocol() {}

    public static byte[] keycode(int action, int keycode, int repeat, int metaState) throws IOException {
        if ((action != ACTION_DOWN && action != ACTION_UP) || keycode < 0 || repeat < 0) {
            throw new IOException("Invalid Scrcpy key event");
        }
        return ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
                .put((byte) TYPE_KEYCODE).put((byte) action).putInt(keycode)
                .putInt(repeat).putInt(metaState).array();
    }

    public static byte[] text(String value) throws IOException {
        if (value == null) throw new IOException("Text is required");
        byte[] utf8 = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (utf8.length > 512) throw new IOException("Scrcpy text is too long");
        return ByteBuffer.allocate(5 + utf8.length).order(ByteOrder.BIG_ENDIAN)
                .put((byte) TYPE_TEXT).putInt(utf8.length).put(utf8).array();
    }

    /** Sends the TEYES clipboard to the phone and optionally pastes it in the active app. */
    public static byte[] setClipboard(long sequence, String value, boolean paste) throws IOException {
        if (sequence == 0 || value == null) throw new IOException("Clipboard sequence and text are required");
        byte[] utf8 = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (utf8.length > MAX_CLIPBOARD_BYTES) throw new IOException("Clipboard text is too large");
        return ByteBuffer.allocate(14 + utf8.length).order(ByteOrder.BIG_ENDIAN)
                .put((byte) TYPE_SET_CLIPBOARD).putLong(sequence).put((byte) (paste ? 1 : 0))
                .putInt(utf8.length).put(utf8).array();
    }

    /** Requests Android to turn the main device display on or off while the Scrcpy session stays alive. */
    public static byte[] setDisplayPower(boolean on) {
        return new byte[]{(byte) TYPE_SET_DISPLAY_POWER, (byte) (on ? 1 : 0)};
    }

    public static byte[] touch(int action, long pointerId, int x, int y, int width, int height,
                               int pressure, int actionButton, int buttons) throws IOException {
        if (action < ACTION_DOWN || action > ACTION_MOVE || x < 0 || y < 0 || width < 2 || height < 2
                || width > 65535 || height > 65535 || x >= width || y >= height
                || pressure < 0 || pressure > 65535) {
            throw new IOException("Invalid Scrcpy touch event");
        }
        return ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
                .put((byte) TYPE_TOUCH).put((byte) action).putLong(pointerId)
                .putInt(x).putInt(y).putShort((short) width).putShort((short) height)
                .putShort((short) pressure).putInt(actionButton).putInt(buttons).array();
    }
}
