package com.carterminal.client;

import android.content.Context;
import com.carterminal.common.AdbTransport;
import com.carterminal.common.ScrcpyDeviceMessage;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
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
    private final int videoBitRate, maxFps, maxSize;
    private final String scid;
    private final String socketName;
    private final ThreadPoolExecutor controlWriter = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(128), runnable -> { Thread thread = new Thread(runnable, "scrcpy-control-writer"); thread.setDaemon(true); return thread; },
            new ThreadPoolExecutor.AbortPolicy());
    private volatile boolean closed;
    private volatile String serverLog = "";
    interface ClipboardListener { void onClipboard(String text); }
    private volatile ClipboardListener clipboardListener;
    private AdbTransport processTransport, videoTransport, controlTransport;
    private AdbTransport audioTransport;
    private AdbTransport.AdbStream processStream, videoStream, audioStream, controlStream;
    private DataInputStream videoInput, audioInput;
    private Thread controlReader;

    ScrcpySession(Context context, String host, int width, int height, int dpi) {
        this(context, host, width, height, dpi, 4000000, 30, 0);
    }

    ScrcpySession(Context context, String host, int width, int height, int dpi,
                  int videoBitRate, int maxFps, int maxSize) {
        if (context == null || host == null || width < 2 || height < 2 || width > 4096 || height > 4096 || dpi < 72 || dpi > 640) {
            throw new IllegalArgumentException("Scrcpy display profile");
        }
        if (videoBitRate < 250000 || videoBitRate > 20000000 || maxFps < 1 || maxFps > 60 || maxSize < 0 || maxSize > 4096) {
            throw new IllegalArgumentException("Scrcpy stream profile");
        }
        this.context = context.getApplicationContext();
        this.host = host;
        this.keyFile = this.context.getNoBackupFilesDir().toPath().resolve("adbkey");
        this.width = width;
        this.height = height;
        this.dpi = dpi;
        this.videoBitRate = videoBitRate;
        this.maxFps = maxFps;
        this.maxSize = maxSize;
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
        StreamConnection audio = openAbstract("localabstract:" + socketName);
        audioTransport = audio.transport;
        audioStream = audio.stream;
        audioInput = new DataInputStream(new AdbStreamInputStream(audioStream));
        StreamConnection control = openAbstract("localabstract:" + socketName);
        controlTransport = control.transport;
        controlStream = control.stream;
        controlReader = new Thread(() -> {
            DataInputStream input = new DataInputStream(new AdbStreamInputStream(controlStream));
            try {
                while (!closed) {
                    ScrcpyDeviceMessage message = ScrcpyDeviceMessage.read(input);
                    if (message.type == ScrcpyDeviceMessage.TYPE_CLIPBOARD) {
                        ClipboardListener listener = clipboardListener;
                        if (listener != null && message.text != null) listener.onClipboard(message.text);
                    }
                }
            } catch (IOException error) {
                if (!closed) { serverLog = "Scrcpy control reader: " + error.getClass().getSimpleName(); com.carterminal.common.CarLog.add(context, serverLog); }
            }
        }, "scrcpy-control-reader");
        controlReader.setDaemon(true);
        controlReader.start();
    }

    void setClipboardListener(ClipboardListener listener) { clipboardListener = listener; }
    DataInputStream videoInput() { return videoInput; }
    DataInputStream audioInput() { return audioInput; }
    void verifyVideoCodec() throws IOException { com.carterminal.common.ScrcpyVideoProtocol.verifyCodec(videoInput); }
    int displayWidth() { return width; }
    int displayHeight() { return height; }
    String serverLog() { return serverLog; }

    void sendControl(byte[] message) {
        if (closed || message == null || controlStream == null || controlWriter.isShutdown()) return;
        byte[] copy = message.clone();
        ControlWrite task = new ControlWrite(copy);
        synchronized (controlWriter) {
            if (isMove(copy)) controlWriter.getQueue().removeIf(queued -> queued instanceof ControlWrite
                    && ((ControlWrite) queued).samePointerMove(copy));
            else if (isPointerEdge(copy)) controlWriter.getQueue().removeIf(queued -> queued instanceof ControlWrite
                    && ((ControlWrite) queued).samePointerMove(copy));
            try { controlWriter.execute(task); }
            catch (RejectedExecutionException full) {
                if (isMove(copy)) return;
                controlWriter.getQueue().removeIf(queued -> queued instanceof ControlWrite && ((ControlWrite) queued).move());
                try { controlWriter.execute(task); } catch (RejectedExecutionException ignored) { }
            }
        }
    }

    private static boolean isMove(byte[] message) { return message.length == 32 && message[0] == 2 && message[1] == 2; }
    private static boolean isPointerEdge(byte[] message) { return message.length == 32 && message[0] == 2 && (message[1] == 0 || message[1] == 1); }

    private final class ControlWrite implements Runnable {
        private final byte[] message;
        ControlWrite(byte[] message) { this.message = message; }
        boolean move() { return isMove(message); }
        boolean samePointerMove(byte[] other) {
            return move() && other.length == 32 && other[0] == 2 && java.nio.ByteBuffer.wrap(message, 2, 8).getLong()
                    == java.nio.ByteBuffer.wrap(other, 2, 8).getLong();
        }
        @Override public void run() {
            try { if (!closed && controlStream != null) controlStream.write(message); }
            catch (Exception e) { serverLog = "Scrcpy control channel: " + e.getMessage(); }
        }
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
        String audioCodec = context.getSharedPreferences("scrcpy", Context.MODE_PRIVATE).getString("audio_codec", "aac");
        if (!"aac".equals(audioCodec) && !"opus".equals(audioCodec) && !"raw".equals(audioCodec)) audioCodec = "aac";
        String command = "CLASSPATH=" + REMOTE_JAR + " app_process / com.genymobile.scrcpy.Server " + VERSION
                + " log_level=warn scid=" + scid + " tunnel_forward=true video=true audio=true control=true"
                + " send_dummy_byte=true send_device_meta=false send_stream_meta=true send_frame_meta=true"
                + " video_codec=h264 video_bit_rate=" + videoBitRate + " max_fps=" + maxFps + " max_size=" + (maxSize == 0 ? edge : maxSize)
                + " audio_codec=" + audioCodec + " audio_bit_rate=128000"
                + " new_display=" + width + "x" + height + "/" + dpi
                + " clipboard_autosync=" + context.getSharedPreferences("scrcpy", Context.MODE_PRIVATE).getBoolean("clipboard_sync", false)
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
        return readOneByte(videoStream);
    }

    private int readOneByte(AdbTransport.AdbStream stream) throws IOException {
        byte[] one = new byte[1];
        int n = stream.read(one);
        if (n != 1) throw new IOException("Scrcpy socket closed before startup");
        return one[0] & 255;
    }

    private AdbTransport connectAdb() throws Exception {
        android.content.SharedPreferences profile = context.getSharedPreferences("wireless_adb", Context.MODE_PRIVATE);
        if (profile.getBoolean("paired", false)) {
            int port = profile.getInt("port", 0);
            String cert = com.carterminal.common.AdbTlsIdentity.loadOrCreateCertificatePem(keyFile);
            return AdbMdnsResolver.connect(context, host, port, profile.getString("device_guid", null), keyFile, cert, 20000);
        }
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
        if (controlReader != null) controlReader.interrupt();
        controlWriter.shutdownNow();
        closeQuietly(controlStream); closeQuietly(audioStream); closeQuietly(videoStream); closeQuietly(processStream);
        closeQuietly(controlTransport); closeQuietly(audioTransport); closeQuietly(videoTransport); closeQuietly(processTransport);
        try { if (videoInput != null) videoInput.close(); } catch (Exception ignored) { }
        try { if (audioInput != null) audioInput.close(); } catch (Exception ignored) { }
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
