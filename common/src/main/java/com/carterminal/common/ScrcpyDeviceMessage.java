package com.carterminal.common;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Reads bounded Scrcpy v5 device-to-client control messages. */
public final class ScrcpyDeviceMessage {
    public static final int TYPE_CLIPBOARD = 0;
    public static final int TYPE_ACK_CLIPBOARD = 1;
    public static final int TYPE_UHID_OUTPUT = 2;
    public static final int MAX_CLIPBOARD_BYTES = (1 << 18) - 5;
    public final int type;
    public final String text;
    public final long sequence;

    private ScrcpyDeviceMessage(int type, String text, long sequence) {
        this.type = type; this.text = text; this.sequence = sequence;
    }
    public static ScrcpyDeviceMessage read(DataInputStream input) throws IOException {
        int type = input.readUnsignedByte();
        if (type == TYPE_CLIPBOARD) {
            int length = input.readInt();
            if (length < 0 || length > MAX_CLIPBOARD_BYTES) throw new IOException("Invalid Scrcpy clipboard length");
            byte[] data = new byte[length];
            input.readFully(data);
            return new ScrcpyDeviceMessage(type, new String(data, StandardCharsets.UTF_8), 0);
        }
        if (type == TYPE_ACK_CLIPBOARD) return new ScrcpyDeviceMessage(type, null, input.readLong());
        if (type == TYPE_UHID_OUTPUT) {
            input.readUnsignedShort();
            int length = input.readUnsignedShort();
            byte[] discard = new byte[length];
            input.readFully(discard);
            return new ScrcpyDeviceMessage(type, null, 0);
        }
        throw new IOException("Unknown Scrcpy device message type: " + type);
    }
}
