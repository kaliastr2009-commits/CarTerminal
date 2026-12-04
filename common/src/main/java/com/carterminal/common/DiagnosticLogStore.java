package com.carterminal.common;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** Bounded rotating, privacy-filtered log store independent of Android APIs. */
public final class DiagnosticLogStore {
    public static final int MAX_FILE_BYTES = 64 * 1024;
    public static final int MAX_TOTAL_BYTES = MAX_FILE_BYTES * 2;
    private static final int MAX_EVENT_CHARS = 900;
    private static final Pattern IPV4 = Pattern.compile("\\b(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?::[0-9]{1,5})?\\b");
    private static final Pattern FINGERPRINT = Pattern.compile("(?i)\\b(?:[0-9a-f]{2}:){15,31}[0-9a-f]{2}\\b");
    private static final Pattern SECRET = Pattern.compile("(?i)(pin|password|token|secret|fingerprint|clipboard|ssid|authorization)\\s*[:=]\\s*[^ ,;]+");

    private final File directory;
    private final File current;
    private final File previous;

    public DiagnosticLogStore(File directory) {
        if (directory == null) throw new IllegalArgumentException("directory");
        this.directory = directory;
        this.current = new File(directory, "car-events.log");
        this.previous = new File(directory, "car-events.old");
    }

    public synchronized void add(String event) {
        if (event == null) return;
        byte[] bytes = (timestamp() + " " + sanitize(event) + "\n").getBytes(StandardCharsets.UTF_8);
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) return;
            if (current.isFile() && current.length() + bytes.length > MAX_FILE_BYTES) rotate();
            try (FileOutputStream output = new FileOutputStream(current, true)) { output.write(bytes); }
        } catch (IOException ignored) { }
    }

    public synchronized String read() {
        StringBuilder text = new StringBuilder();
        append(text, previous);
        append(text, current);
        return text.length() == 0 ? "Нет событий" : text.toString();
    }

    public static String sanitize(String event) {
        String value = event.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
        value = IPV4.matcher(value).replaceAll("[IP]");
        value = FINGERPRINT.matcher(value).replaceAll("[FINGERPRINT]");
        value = SECRET.matcher(value).replaceAll("$1=[REDACTED]");
        if (value.length() > MAX_EVENT_CHARS) value = value.substring(0, MAX_EVENT_CHARS) + "…";
        return value;
    }

    private void rotate() throws IOException {
        File next = new File(directory, "car-events.rotate");
        if (next.exists() && !next.delete()) throw new IOException("Cannot clear temporary log");
        if (!current.renameTo(next)) {
            try (FileOutputStream truncate = new FileOutputStream(current, false)) { }
            return;
        }
        if (previous.exists() && !previous.delete()) {
            next.delete();
            throw new IOException("Cannot replace previous log");
        }
        if (!next.renameTo(previous)) next.delete();
    }

    private static void append(StringBuilder output, File file) {
        if (!file.isFile()) return;
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream bytes = new ByteArrayOutputStream(MAX_FILE_BYTES)) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1 && bytes.size() < MAX_FILE_BYTES) {
                int keep = Math.min(count, MAX_FILE_BYTES - bytes.size());
                bytes.write(buffer, 0, keep);
            }
            output.append(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException ignored) { }
    }

    private static String timestamp() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }
}
