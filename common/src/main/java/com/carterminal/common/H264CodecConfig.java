package com.carterminal.common;

import java.io.IOException;

/** Extracts AVC SPS/PPS codec-specific data from a Scrcpy Annex-B configuration packet. */
public final class H264CodecConfig {
    private H264CodecConfig() { }

    public static byte[][] splitSpsPps(byte[] data) throws IOException {
        if (data == null) throw new IOException("H.264 configuration is missing");
        byte[] sps = null, pps = null;
        int i = 0;
        while (i < data.length) {
            int start = findStart(data, i);
            if (start < 0) break;
            int prefix = data[start + 2] == 1 ? 3 : 4;
            int nalStart = start + prefix;
            int next = findStart(data, nalStart);
            int end = next < 0 ? data.length : next;
            if (nalStart < end) {
                int type = data[nalStart] & 0x1f;
                byte[] nal = new byte[end - nalStart + 4];
                nal[0] = 0; nal[1] = 0; nal[2] = 0; nal[3] = 1;
                System.arraycopy(data, nalStart, nal, 4, end - nalStart);
                if (type == 7) sps = nal;
                else if (type == 8) pps = nal;
            }
            i = end;
        }
        if (sps == null || pps == null) throw new IOException("H.264 SPS/PPS are missing");
        return new byte[][]{sps, pps};
    }

    private static int findStart(byte[] data, int from) {
        for (int i = from; i + 3 <= data.length; i++) {
            if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1) return i;
            if (i + 4 <= data.length && data[i] == 0 && data[i + 1] == 0
                    && data[i + 2] == 0 && data[i + 3] == 1) return i;
        }
        return -1;
    }
}
