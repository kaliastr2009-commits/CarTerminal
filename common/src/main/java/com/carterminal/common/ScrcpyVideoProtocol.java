package com.carterminal.common;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;

/** Parser for scrcpy v5 stream metadata and frame packets (big-endian video stream). */
public final class ScrcpyVideoProtocol {
    public static final int H264 = 0x68323634;
    private static final long SESSION_FLAG = 1L << 63;
    private static final long CONFIG_FLAG = 1L << 62;
    private static final long KEY_FRAME_FLAG = 1L << 61;
    private static final long PTS_MASK = (1L << 61) - 1;
    private static final int MAX_FRAME_SIZE = 8 * 1024 * 1024;

    public static final class Item {
        public final boolean session;
        public final int width;
        public final int height;
        public final long ptsUs;
        public final boolean config;
        public final boolean keyFrame;
        public final byte[] data;

        private Item(int width, int height) {
            this.session = true; this.width = width; this.height = height;
            this.ptsUs = 0; this.config = false; this.keyFrame = false; this.data = new byte[0];
        }
        private Item(long ptsUs, boolean config, boolean keyFrame, byte[] data) {
            this.session = false; this.width = 0; this.height = 0;
            this.ptsUs = ptsUs; this.config = config; this.keyFrame = keyFrame; this.data = data;
        }
    }

    private ScrcpyVideoProtocol() {}

    public static void verifyCodec(DataInputStream input) throws IOException {
        if (input.readInt() != H264) throw new IOException("Scrcpy stream codec is not H.264");
    }

    public static Item readItem(DataInputStream input) throws IOException {
        int first;
        try { first = input.readInt(); } catch (EOFException e) { throw e; }
        int second = input.readInt();
        int third = input.readInt();
        if ((first & 0x80000000) != 0) {
            if (second < 2 || third < 2 || second > 65535 || third > 65535) throw new IOException("Invalid Scrcpy session dimensions");
            return new Item(second, third);
        }
        long flagsAndPts = ((long) first << 32) | (second & 0xffffffffL);
        int size = third;
        if (size <= 0 || size > MAX_FRAME_SIZE) throw new IOException("Invalid Scrcpy frame size");
        byte[] data = new byte[size];
        input.readFully(data);
        return new Item(flagsAndPts & PTS_MASK, (flagsAndPts & CONFIG_FLAG) != 0,
                (flagsAndPts & KEY_FRAME_FLAG) != 0, data);
    }
}
