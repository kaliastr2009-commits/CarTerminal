package com.carterminal.common;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/** Small, privacy-filtered rotating diagnostic log stored only in app-private storage. */
public final class CarLog {
    private static final int MAX_FILE_BYTES = 64 * 1024;
    private static final int MAX_EVENT_CHARS = 900;
    private static final Pattern IPV4 = Pattern.compile("\\b(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?::[0-9]{1,5})?\\b");
    private static final Pattern FINGERPRINT = Pattern.compile("(?i)\\b(?:[0-9a-f]{2}:){15,31}[0-9a-f]{2}\\b");
    private static final Pattern SECRET = Pattern.compile("(?i)(pin|password|token|secret|fingerprint|clipboard|ssid|authorization)\\s*[:=]\\s*[^ ,;]+");
    private static volatile boolean crashHandlerInstalled;

    private CarLog() {}

    public static synchronized void add(Context context, String event) {
        if (context == null || event == null) return;
        File dir = context.getFilesDir();
        File current = new File(dir, "car-events.log");
        File previous = new File(dir, "car-events.old");
        String line = timestamp() + " " + sanitize(event) + "\n";
        byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
        try {
            if (current.isFile() && current.length() + bytes.length > MAX_FILE_BYTES) {
                File next = new File(dir, "car-events.rotate");
                next.delete();
                if (current.renameTo(next)) {
                    previous.delete();
                    if (!next.renameTo(previous)) next.delete();
                } else {
                    try (FileOutputStream truncate = new FileOutputStream(current, false)) { }
                }
            }
            try (FileOutputStream output = new FileOutputStream(current, true)) {
                output.write(bytes);
            }
        } catch (IOException ignored) { }
    }

    /** Installs a process-wide crash logger while preserving Android's previous handler. */
    public static synchronized void installCrashHandler(Context context) {
        if (crashHandlerInstalled || context == null) return;
        crashHandlerInstalled = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            StringWriter trace = new StringWriter();
            error.printStackTrace(new PrintWriter(trace));
            add(app, "UNCAUGHT " + error.getClass().getSimpleName() + ": " + error.getMessage() + " | " + trace);
            if (previous != null) previous.uncaughtException(thread, error);
        });
    }

    public static synchronized String read(Context context) {
        if (context == null) return "Журнал недоступен";
        File dir = context.getFilesDir();
        StringBuilder text = new StringBuilder();
        append(text, new File(dir, "car-events.old"));
        append(text, new File(dir, "car-events.log"));
        return text.length() == 0 ? "Нет событий" : text.toString();
    }

    /** Writes a bounded, privacy-filtered snapshot for explicit sharing by the user. */
    public static synchronized File export(Context context) throws IOException {
        File file = new File(context.getCacheDir(), "carterminal-diagnostics.txt");
        byte[] bytes = read(context).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES * 2 + 64) throw new IOException("Журнал превышает допустимый размер");
        try (FileOutputStream output = new FileOutputStream(file, false)) { output.write(bytes); }
        return file;
    }

    private static void append(StringBuilder output, File file) {
        if (!file.isFile()) return;
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream bytes = new ByteArrayOutputStream(MAX_FILE_BYTES)) {
            byte[] buffer = new byte[4096]; int count;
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

    private static String sanitize(String event) {
        String value = event.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
        value = IPV4.matcher(value).replaceAll("[IP]");
        value = FINGERPRINT.matcher(value).replaceAll("[FINGERPRINT]");
        value = SECRET.matcher(value).replaceAll("$1=[REDACTED]");
        if (value.length() > MAX_EVENT_CHARS) value = value.substring(0, MAX_EVENT_CHARS) + "…";
        return value;
    }
}
