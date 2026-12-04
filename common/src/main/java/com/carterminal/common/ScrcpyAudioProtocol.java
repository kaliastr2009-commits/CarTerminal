package com.carterminal.common;

import java.io.DataInputStream;
import java.io.IOException;

/** Codec identifiers used by Scrcpy's independent audio stream. */
public final class ScrcpyAudioProtocol {
    public static final int OPUS = 0x6f707573;
    public static final int AAC = 0x00616163;
    public static final int FLAC = 0x666c6163;
    public static final int RAW = 0x00726177;
    public static final int DISABLED = 0;
    public static final int ERROR = 1;

    private ScrcpyAudioProtocol() {}

    public static int readCodecId(DataInputStream input) throws IOException {
        int codec = input.readInt();
        if (codec == DISABLED) return codec;
        if (codec == ERROR) throw new IOException("Scrcpy audio stream configuration failed");
        if (codec != OPUS && codec != AAC && codec != FLAC && codec != RAW) {
            throw new IOException("Unknown Scrcpy audio codec id: 0x" + Integer.toHexString(codec));
        }
        return codec;
    }
}
