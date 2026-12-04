package com.carterminal.client;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.os.Environment;
import com.carterminal.common.ScrcpyAudioProtocol;
import com.carterminal.common.H264CodecConfig;
import com.carterminal.common.ScrcpyVideoProtocol;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Bounded asynchronous H.264/AAC MP4 recorder for the active Scrcpy session. */
final class ScrcpyRecorder {
    interface Listener { void onFinished(File file, String error); }
    private static final long MAX_BYTES = 256L * 1024L * 1024L;
    private static final long MAX_DURATION_US = 10L * 60L * 1000000L;
    private static final long MAX_QUEUE_BYTES = 8L * 1024L * 1024L;
    private final File output;
    private final Listener listener;
    private final ArrayBlockingQueue<Command> queue = new ArrayBlockingQueue<>(256);
    private final AtomicLong queuedBytes = new AtomicLong();
    private volatile boolean accepting = true;
    private volatile boolean finishRequested;
    private volatile String failure;
    private final Thread worker;

    ScrcpyRecorder(Context context, Listener listener) throws IOException {
        this.listener = listener;
        File dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) dir = new File(context.getFilesDir(), "recordings");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Не удалось создать папку записей");
        output = new File(dir, "carterminal-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss-SSS", java.util.Locale.US)
                .format(new java.util.Date()) + ".mp4");
        worker = new Thread(this::run, "carterminal-mp4-recorder");
        worker.setDaemon(true);
        worker.start();
    }

    File getOutput() { return output; }

    void video(ScrcpyVideoProtocol.Item item, int width, int height) {
        if (item == null || !accepting) return;
        if (item.config) {
            try {
                byte[][] csd = H264CodecConfig.splitSpsPps(item.data);
                MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
                format.setByteBuffer("csd-0", ByteBuffer.wrap(csd[0]));
                format.setByteBuffer("csd-1", ByteBuffer.wrap(csd[1]));
                offer(new Format(true, format), 0);
            } catch (Exception e) { fail("Не удалось подготовить H.264: " + e.getMessage()); }
            return;
        }
        if (item.data.length == 0) return;
        int flags = item.keyFrame ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
        offer(new Sample(true, item.ptsUs, flags, item.data.clone()), item.data.length);
    }

    void audio(int codecId, ScrcpyVideoProtocol.Item item) {
        if (item == null || !accepting || item.session || item.data.length == 0) return;
        if (codecId != ScrcpyAudioProtocol.AAC) {
            fail("MP4-запись требует AAC. Остановите Scrcpy, выберите AAC и запустите сеанс снова.");
            return;
        }
        if (item.config) {
            try {
                MediaFormat format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, 48000, 2);
                format.setInteger(MediaFormat.KEY_AAC_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                format.setByteBuffer("csd-0", ByteBuffer.wrap(item.data.clone()));
                offer(new Format(false, format), 0);
            } catch (Exception e) { fail("Не удалось подготовить AAC: " + e.getMessage()); }
            return;
        }
        offer(new Sample(false, item.ptsUs, 0, item.data.clone()), item.data.length);
    }

    private void offer(Command command, int bytes) {
        if (!accepting) return;
        long total = queuedBytes.addAndGet(bytes);
        if (total > MAX_QUEUE_BYTES || !queue.offer(command)) {
            queuedBytes.addAndGet(-bytes);
            fail("Поток записи перегружен; запись остановлена для защиты памяти");
        }
    }

    private void fail(String message) {
        failure = message;
        accepting = false;
        finishRequested = true;
    }

    void stop() { accepting = false; finishRequested = true; }

    private void run() {
        MediaMuxer muxer = null;
        int videoTrack = -1, audioTrack = -1;
        MediaFormat videoFormat = null, audioFormat = null;
        boolean started = false, gotKeyFrame = false;
        long firstPts = -1, bytesWritten = 0;
        ArrayList<Sample> pending = new ArrayList<>();
        long pendingBytes = 0;
        String error = null;
        try {
            while (true) {
                Command command = queue.poll(200, TimeUnit.MILLISECONDS);
                if (command instanceof Format) {
                    Format format = (Format) command;
                    if (format.video) {
                        if (videoFormat != null && !sameFormat(videoFormat, format.format)) throw new IOException("Разрешение видеопотока изменилось");
                        videoFormat = format.format;
                    } else {
                        if (audioFormat != null && !sameAudio(audioFormat, format.format)) throw new IOException("Формат звука изменился");
                        audioFormat = format.format;
                    }
                    if (!started && videoFormat != null && audioFormat != null) {
                        muxer = new MediaMuxer(output.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                        videoTrack = muxer.addTrack(videoFormat);
                        audioTrack = muxer.addTrack(audioFormat);
                        muxer.start();
                        started = true;
                        for (Sample sample : pending) {
                            if (!sample.video || sample.keyFrame()) {
                                if (sample.video) gotKeyFrame = true;
                                if (!sample.video || gotKeyFrame) {
                                    bytesWritten += write(muxer, sample.video ? videoTrack : audioTrack, sample);
                                    if (firstPts < 0) firstPts = sample.pts;
                                }
                            } else if (gotKeyFrame) bytesWritten += write(muxer, videoTrack, sample);
                        }
                        pending.clear();
                        pendingBytes = 0;
                    }
                } else if (command instanceof Sample) {
                    Sample sample = (Sample) command;
                    queuedBytes.addAndGet(-sample.data.length);
                    if (!started) {
                        pending.add(sample);
                        pendingBytes += sample.data.length;
                        if (pendingBytes > MAX_QUEUE_BYTES) throw new IOException("Нет конфигурации обоих потоков кодека");
                    } else {
                        if (sample.video && !gotKeyFrame) {
                            if (!sample.keyFrame()) continue;
                            gotKeyFrame = true;
                        }
                        bytesWritten += write(muxer, sample.video ? videoTrack : audioTrack, sample);
                        if (firstPts < 0) firstPts = sample.pts;
                        if (firstPts >= 0 && sample.pts - firstPts > MAX_DURATION_US)
                            throw new IOException("Достигнут лимит записи 10 минут; начните новый фрагмент");
                        if (bytesWritten > MAX_BYTES)
                            throw new IOException("Достигнут лимит файла 256 МБ; начните новый фрагмент");
                    }
                }
                if (finishRequested && queue.isEmpty()) break;
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        } finally {
            accepting = false;
            if (muxer != null) {
                if (started) try { muxer.stop(); } catch (Exception e) { if (error == null) error = "Не удалось закрыть MP4: " + e.getMessage(); }
                try { muxer.release(); } catch (Exception ignored) { }
            }
            if (!started || !output.isFile() || output.length() == 0) {
                if (output.exists()) output.delete();
                if (error == null && failure != null) error = failure;
                if (error == null) error = "Не получены конфигурации H.264/AAC";
                output.delete();
                if (listener != null) listener.onFinished(null, error);
            } else {
                if (error == null) error = failure;
                if (listener != null) listener.onFinished(output, error);
            }
        }
    }

    private static long write(MediaMuxer muxer, int track, Sample sample) throws IOException {
        if (sample.video && sample.pts < 0) return 0;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        info.set(0, sample.data.length, sample.pts, sample.flags);
        try { muxer.writeSampleData(track, ByteBuffer.wrap(sample.data), info); }
        catch (RuntimeException e) { throw new IOException("MediaMuxer: " + e.getMessage(), e); }
        return sample.data.length;
    }

    private static boolean sameFormat(MediaFormat a, MediaFormat b) {
        return a.getInteger(MediaFormat.KEY_WIDTH) == b.getInteger(MediaFormat.KEY_WIDTH)
                && a.getInteger(MediaFormat.KEY_HEIGHT) == b.getInteger(MediaFormat.KEY_HEIGHT);
    }
    private static boolean sameAudio(MediaFormat a, MediaFormat b) {
        return a.getInteger(MediaFormat.KEY_SAMPLE_RATE) == b.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                && a.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == b.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
    }
    private static boolean keyFrame(Sample sample) { return sample.keyFrame(); }



    private interface Command { }
    private static final class Format implements Command {
        final boolean video; final MediaFormat format;
        Format(boolean video, MediaFormat format) { this.video = video; this.format = format; }
    }
    private static final class Sample implements Command {
        final boolean video; final long pts; final int flags; final byte[] data;
        Sample(boolean video, long pts, int flags, byte[] data) { this.video = video; this.pts = pts; this.flags = flags; this.data = data; }
        boolean keyFrame() { return video && (flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0; }
    }
}
