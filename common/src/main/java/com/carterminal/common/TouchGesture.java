package com.carterminal.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Bounded sampled touch paths shared by the client and AccessibilityService. */
public final class TouchGesture {
    private static final int MAGIC = 0x4d545031; // MTP1
    public static final int MAX_POINTERS = 10;
    public static final int MAX_SAMPLES = 128;
    public static final int MAX_DURATION_MS = 10_000;

    private TouchGesture() {}

    public static byte[] encode(int totalDurationMs, List<Stroke> strokes) throws IOException {
        validate(totalDurationMs, strokes);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(MAGIC);
        out.writeInt(totalDurationMs);
        out.writeInt(strokes.size());
        for (Stroke stroke : strokes) {
            out.writeInt(stroke.startMs);
            out.writeInt(stroke.durationMs);
            out.writeInt(stroke.points.length / 2);
            for (float point : stroke.points) out.writeFloat(point);
        }
        out.flush();
        return bytes.toByteArray();
    }

    public static List<Stroke> decode(byte[] data) throws IOException {
        if (data == null || data.length < 24 || data.length > 32_000) throw new IOException("gesture size");
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        if (in.readInt() != MAGIC) throw new IOException("gesture magic");
        int total = in.readInt();
        int count = in.readInt();
        if (count < 1 || count > MAX_POINTERS) throw new IOException("pointer count");
        List<Stroke> strokes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int start = in.readInt();
            int duration = in.readInt();
            int samples = in.readInt();
            if (samples < 1 || samples > MAX_SAMPLES || in.available() < samples * 8) throw new IOException("sample count");
            float[] points = new float[samples * 2];
            for (int j = 0; j < points.length; j++) points[j] = in.readFloat();
            strokes.add(new Stroke(start, duration, points));
        }
        if (in.available() != 0) throw new IOException("trailing gesture data");
        validate(total, strokes);
        return strokes;
    }

    private static void validate(int total, List<Stroke> strokes) throws IOException {
        if (total < 1 || total > MAX_DURATION_MS || strokes == null || strokes.isEmpty() || strokes.size() > MAX_POINTERS) {
            throw new IOException("gesture bounds");
        }
        for (Stroke stroke : strokes) {
            if (stroke.startMs < 0 || stroke.startMs > total || stroke.durationMs < 1 || stroke.durationMs > MAX_DURATION_MS
                    || (long) stroke.startMs + stroke.durationMs > total || stroke.points == null
                    || stroke.points.length < 2 || stroke.points.length % 2 != 0
                    || stroke.points.length / 2 > MAX_SAMPLES) throw new IOException("stroke bounds");
            for (float point : stroke.points) {
                if (!Float.isFinite(point) || point < 0f || point > 1f) throw new IOException("gesture coordinate");
            }
        }
    }

    public static final class Stroke {
        public final int startMs;
        public final int durationMs;
        public final float[] points;

        public Stroke(int startMs, int durationMs, float[] points) {
            this.startMs = startMs;
            this.durationMs = durationMs;
            this.points = points == null ? null : points.clone();
        }
    }
}
