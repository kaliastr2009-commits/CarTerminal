package com.carterminal.client;

import android.content.Context;
import com.carterminal.common.AdbTransport;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/** Starts the pinned Scrcpy Android server as the explicitly authorized ADB shell user. */
final class ScrcpySession implements Closeable {
    private static final String VERSION = "5.0.1";
    private static final int ADB_PORT = 5555;
    private static final String REMOTE_JAR = "/data/local/tmp/carterminal/scrcpy-server-v5.0.1.jar";
    private final Context context;
    private final String host;
    private final Path keyFile;
    private final int width, height, dpi;
    private final String scid;
    private final String socketName;
    private final ExecutorService controlWriter = Executors.newSingleThreadExecutor();
    private volatile boolean closed;
    private volatile String serverLog = "";
    private AdbTransport processTransport, videoTransport, controlTransport;
    private AdbTransport.AdbStream processStream, videoStream, controlStream;
    private DataInputStream videoInput;

    ScrcpySession(Context context, String host, int width, int height, int dpi) {
        if (context == null || host == null || width < 2 || height < 2 || width > 4096 || height > 4096 || dpi < 72 || dpi > 640) {
            throw new IllegalArgumentException("Scrcpy display profile");
        }
        this.context = context.getApplicationContext();
        this.host = host;
        this.keyFile = this.context.getNoBackupFilesDir().toPath().resolve("adbkey");
        this.width = width;
        this.height = height;
        this.dpi = dpi;
        this.scid = String.format(Locale.ROOT, "%08x", (int) (System.nanoTime() & 0x7fffffff));
        this.socketName = "scrcpy_" + scid;
    }

    void connect() throws Exception {
        installServerAsset();
        String launcher = findStockLauncher();
        startServer(launcher);
        StreamConnection video = openAbstract("localabstract:" + socketName);
        videoTransport = video.transport;
        videoStream = video.stream;
        int dummy = readOneByte();
        if (dummy != 0) throw new IOException("Scrcpy server startup failed: " + serverLog);
        videoInput = new DataInputStream(new AdbStreamInputStream(videoStream));
        StreamConnection control = openAbstract("localabstract:" + socketName);
        controlTransport = control.transport;
        controlStream = control.stream;
    }

    DataInputStream videoInput() { return videoInput; }
    void verifyVideoCodec() throws IOException { com.carterminal.common.ScrcpyVideoProtocol.verifyCodec(videoInput); }
    int displayWidth() { return width; }
    int displayHeight() { return height; }
    String serverLog() { return serverLog; }

    void sendControl(byte[] message) {
        if (closed || message == null || controlStream == null || controlWriter.isShutdown()) return;
        try {
            controlWriter.execute(() -> {
                try { controlStream.write(message); }
                catch (Exception e) { serverLog = "Scrcpy control channel: " + e.getMessage(); }
            });
        } catch (RejectedExecutionException ignored) { }
    }

    private void installServerAsset() throws Exception {
        try (InputStream asset = context.getAssets().open("scrcpy-server-v" + VERSION + ".jar")) {
            AdbTransport adb = connectAdb();
            try {
                AdbTransport.AdbStream stream = adb.open("shell:mkdir -p /data/local/tmp/carterminal && cat > " + REMOTE_JAR);
                try (AdbTransport.AdbStream output = stream) {
                    byte[] buffer = new byte[16384];
                    int n;
                    while ((n = asset.read(buffer)) != -1) {
                        byte[] chunk = new byte[n];
                        System.arraycopy(buffer, 0, chunk, 0, n);
                        output.write(chunk);
                    }
                }
            } finally { adb.close(); }
        }
        try (AdbTransport adb = connectAdb()) {
            String size = new String(adb.shell("wc -c < " + REMOTE_JAR, 128), StandardCharsets.UTF_8).trim();
            if (!"733930".equals(size)) throw new IOException("Scrcpy server upload size mismatch: " + size);
        }
    }

    private String findStockLauncher() {
        try (AdbTransport adb = connectAdb()) {
            String output = new String(adb.shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME", 2048), StandardCharsets.UTF_8);
            for (String line : output.split("\\R")) {
                String value = line.trim();
                int slash = value.indexOf('/');
                if (slash > 0) value = value.substring(0, slash);
                if (value.matches("[A-Za-z0-9._]{3,160}")) return value;
            }
        } catch (Exception e) { serverLog = "Launcher lookup unavailable: " + e.getMessage(); }
        return null;
    }

    private void startServer(String launcher) throws Exception {
        int edge = Math.max(width, height);
        String command = "CLASSPATH=" + REMOTE_JAR + " app_process / com.genymobile.scrcpy.Server " + VERSION
                + " log_level=warn scid=" + scid + " tunnel_forward=true video=true audio=false control=true"
                + " send_dummy_byte=true send_device_meta=false send_stream_meta=true send_frame_meta=true"
                + " video_codec=h264 video_bit_rate=5000000 max_fps=30 max_size=" + edge
                + " new_display=" + width + "x" + height + "/" + dpi
                + " vd_system_decorations=true cleanup=true"
                + (launcher == null ? "" : " start_app=" + launcher);
        processTransport = connectAdb();
        processStream = processTransport.open("shell:" + command);
        Thread logs = new Thread(() -> {
            byte[] buffer = new byte[4096];
            ByteArrayOutputStream recent = new ByteArrayOutputStream();
            try {
                int n;
                while (!closed && (n = processStream.read(buffer)) >= 0) {
                    int keep = Math.min(n, 2048);
                    if (recent.size() + keep > 8192) recent.reset();
                    recent.write(buffer, 0, keep);
                    serverLog = recent.toString("UTF-8").trim();
                }
            } catch (Exception e) { if (!closed) serverLog = e.getMessage(); }
        }, "scrcpy-server-log");
        logs.setDaemon(true);
        logs.start();
    }

    private int readOneByte() throws IOException {
        byte[] one = new byte[1];
        int n = videoStream.read(one);
        if (n != 1) throw new IOException("Scrcpy video socket closed before startup");
        return one[0] & 255;
    }

    private AdbTransport connectAdb() throws Exception {
        return AdbTransport.connect(host, ADB_PORT, keyFile, 20000);
    }

    private StreamConnection openAbstract(String service) throws Exception {
        Exception failure = null;
        for (int attempt = 0; attempt < 20 && !closed; attempt++) {
            AdbTransport adb = connectAdb();
            try { return new StreamConnection(adb, adb.open(service)); }
            catch (Exception e) { failure = e; adb.close(); Thread.sleep(250); }
        }
        throw new IOException("Scrcpy local socket did not appear: " + service, failure);
    }

    private static final class StreamConnection {
        final AdbTransport transport;
        final AdbTransport.AdbStream stream;
        StreamConnection(AdbTransport transport, AdbTransport.AdbStream stream) { this.transport = transport; this.stream = stream; }
    }

    @Override public void close() {
        closed = true;
        controlWriter.shutdownNow();
        closeQuietly(controlStream); closeQuietly(videoStream); closeQuietly(processStream);
        closeQuietly(controlTransport); closeQuietly(videoTransport); closeQuietly(processTransport);
        try { if (videoInput != null) videoInput.close(); } catch (Exception ignored) { }
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable != null) try { closeable.close(); } catch (Exception ignored) { }
    }

    private static final class AdbStreamInputStream extends InputStream {
        private final AdbTransport.AdbStream stream;
        private final byte[] packet = new byte[65536];
        private int offset, length;
        AdbStreamInputStream(AdbTransport.AdbStream stream) { this.stream = stream; }
        @Override public int read() throws IOException {
            byte[] one = new byte[1];
            return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
        }
        @Override public int read(byte[] bytes, int start, int count) throws IOException {
            if (bytes == null) throw new NullPointerException("bytes");
            if (start < 0 || count < 0 || count > bytes.length - start) throw new IndexOutOfBoundsException();
            if (count == 0) return 0;
            while (offset >= length) {
                length = stream.read(packet);
                offset = 0;
                if (length < 0) return -1;
                if (length == 0) continue;
            }
            int copied = Math.min(count, length - offset);
            System.arraycopy(packet, offset, bytes, start, copied);
            offset += copied;
            return copied;
        }
        @Override public void close() { stream.close(); }
    }
}
