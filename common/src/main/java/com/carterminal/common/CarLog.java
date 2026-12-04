package com.carterminal.common;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/** Android adapter for the bounded diagnostic log store. */
public final class CarLog {
    private static final Object STORE_LOCK = new Object();
    private static volatile boolean crashHandlerInstalled;

    private CarLog() { }

    public static void add(Context context, String event) {
        if (context == null) return;
        synchronized (STORE_LOCK) { new DiagnosticLogStore(context.getFilesDir()).add(event); }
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

    public static String read(Context context) {
        if (context == null) return "Журнал недоступен";
        synchronized (STORE_LOCK) { return new DiagnosticLogStore(context.getFilesDir()).read(); }
    }

    /** Writes a bounded, privacy-filtered snapshot for explicit sharing by the user. */
    public static File export(Context context) throws IOException {
        if (context == null) throw new IOException("Контекст приложения недоступен");
        synchronized (STORE_LOCK) {
            File file = new File(context.getCacheDir(), "carterminal-diagnostics.txt");
            byte[] bytes = new DiagnosticLogStore(context.getFilesDir()).read().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > DiagnosticLogStore.MAX_TOTAL_BYTES + 64)
                throw new IOException("Журнал превышает допустимый размер");
            try (FileOutputStream output = new FileOutputStream(file, false)) { output.write(bytes); }
            return file;
        }
    }
}
