package com.carterminal.client;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaFormat;
import com.carterminal.common.ScrcpyAudioProtocol;
import com.carterminal.common.ScrcpyPlaybackClock;
import com.carterminal.common.ScrcpyVideoProtocol;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

/** AAC/Opus/PCM receiver for Scrcpy's separate stream. Failures are isolated from video. */
final class ScrcpyAudioPlayer {
    private ScrcpyAudioPlayer() {}

    static void play(DataInputStream input, BooleanSupplier active, ScrcpyPlaybackClock clock, PacketListener listener) throws Exception {
        int codecId = ScrcpyAudioProtocol.readCodecId(input);
        if (codecId == ScrcpyAudioProtocol.DISABLED) throw new IOException("Scrcpy сообщил: системный звук недоступен на этом Android");
        if (codecId == ScrcpyAudioProtocol.RAW) {
            playRaw(input, active, clock, listener);
            return;
        }
        if (codecId != ScrcpyAudioProtocol.AAC && codecId != ScrcpyAudioProtocol.OPUS)
            throw new IOException("Неподдерживаемый аудиокодек 0x" + Integer.toHexString(codecId));

        String mime = codecId == ScrcpyAudioProtocol.OPUS
                ? MediaFormat.MIMETYPE_AUDIO_OPUS : MediaFormat.MIMETYPE_AUDIO_AAC;
        MediaCodec decoder = null;
        AudioTrack track = null;
        try {
            MediaFormat format = MediaFormat.createAudioFormat(mime, 48000, 2);
            if (codecId == ScrcpyAudioProtocol.AAC)
                format.setInteger(MediaFormat.KEY_AAC_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536);
            decoder = MediaCodec.createDecoderByType(mime);
            decoder.configure(format, null, null, 0);
            decoder.start();
            while (active.getAsBoolean()) {
                ScrcpyVideoProtocol.Item item = ScrcpyVideoProtocol.readItem(input);
                if (item.session) throw new IOException("Unexpected session header in Scrcpy audio stream");
                if (listener != null) listener.onPacket(codecId, item);
                int index = decoder.dequeueInputBuffer(100000);
                if (index < 0) {
                    track = drain(decoder, track, clock, active);
                    index = decoder.dequeueInputBuffer(100000);
                }
                if (index < 0) throw new IOException("Audio decoder is not consuming packets");
                ByteBuffer buffer = decoder.getInputBuffer(index);
                buffer.clear();
                if (item.data.length > buffer.remaining()) throw new IOException("Scrcpy AAC packet is too large");
                buffer.put(item.data);
                int flags = item.config ? MediaCodec.BUFFER_FLAG_CODEC_CONFIG : 0;
                decoder.queueInputBuffer(index, 0, item.data.length, item.ptsUs, flags);
                track = drain(decoder, track, clock, active);
            }
        } finally {
            if (decoder != null) try { decoder.stop(); decoder.release(); } catch (Exception ignored) { }
            if (track != null) try { track.pause(); track.flush(); track.release(); } catch (Exception ignored) { }
        }
    }

    private static void playRaw(DataInputStream input, BooleanSupplier active, ScrcpyPlaybackClock clock, PacketListener listener) throws Exception {
        AudioTrack track = null;
        try {
            while (active.getAsBoolean()) {
                ScrcpyVideoProtocol.Item item = ScrcpyVideoProtocol.readItem(input);
                if (listener != null && !item.session) listener.onPacket(ScrcpyAudioProtocol.RAW, item);
                if (item.session || item.config || item.data.length == 0) continue;
                clock.await(item.ptsUs, active::getAsBoolean);
                if (track == null) track = createRawTrack();
                int offset = 0;
                while (offset < item.data.length) {
                    int written = track.write(item.data, offset, item.data.length - offset, AudioTrack.WRITE_BLOCKING);
                    if (written <= 0) throw new IOException("TEYES PCM AudioTrack error: " + written);
                    offset += written;
                }
            }
        } finally {
            if (track != null) try { track.pause(); track.flush(); track.release(); } catch (Exception ignored) { }
        }
    }

    private static AudioTrack createRawTrack() throws IOException {
        int rate = 48000;
        int channels = 2;
        int mask = AudioFormat.CHANNEL_OUT_STEREO;
        int encoding = AudioFormat.ENCODING_PCM_16BIT;
        int minimum = AudioTrack.getMinBufferSize(rate, mask, encoding);
        if (minimum <= 0) throw new IOException("TEYES не поддерживает выход PCM 48 кГц");
        AudioFormat output = new AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask).setEncoding(encoding).build();
        AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        AudioTrack track = new AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(output)
                .setBufferSizeInBytes(Math.max(minimum, rate * channels * 2 / 10))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        if (track.getState() != AudioTrack.STATE_INITIALIZED) { track.release(); throw new IOException("Не удалось открыть PCM аудиовыход TEYES"); }
        track.play();
        return track;
    }

    private static AudioTrack drain(MediaCodec decoder, AudioTrack track, ScrcpyPlaybackClock clock, BooleanSupplier active) throws IOException {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int index;
        while ((index = decoder.dequeueOutputBuffer(info, 0)) >= 0) {
            ByteBuffer output = decoder.getOutputBuffer(index);
            try {
                if (output != null && info.size > 0) {
                    try { clock.await(info.presentationTimeUs, active::getAsBoolean); }
                    catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return track; }
                    if (track == null) track = createTrack(decoder.getOutputFormat());
                    output.position(info.offset);
                    output.limit(info.offset + info.size);
                    byte[] pcm = new byte[info.size];
                    output.get(pcm);
                    int offset = 0;
                    while (offset < pcm.length) {
                        int written = track.write(pcm, offset, pcm.length - offset, AudioTrack.WRITE_BLOCKING);
                        if (written <= 0) throw new IOException("TEYES AudioTrack error: " + written);
                        offset += written;
                    }
                }
            } finally { decoder.releaseOutputBuffer(index, false); }
        }
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED && track == null) track = createTrack(decoder.getOutputFormat());
        return track;
    }

    private static AudioTrack createTrack(MediaFormat decoded) throws IOException {
        int rate = decoded.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 48000;
        int channels = decoded.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
        int mask = channels == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
        int encoding = decoded.containsKey(MediaFormat.KEY_PCM_ENCODING)
                ? decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
        int minimum = AudioTrack.getMinBufferSize(rate, mask, encoding);
        if (minimum <= 0) throw new IOException("TEYES не поддерживает выходной формат системного звука");
        AudioFormat output = new AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask).setEncoding(encoding).build();
        AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        AudioTrack track = new AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(output)
                .setBufferSizeInBytes(Math.max(minimum, rate * channels * 2 / 10))
                .setTransferMode(AudioTrack.MODE_STREAM).build();
        if (track.getState() != AudioTrack.STATE_INITIALIZED) { track.release(); throw new IOException("Не удалось открыть аудиовыход TEYES"); }
        track.play();
        return track;
    }

    interface PacketListener { void onPacket(int codecId, ScrcpyVideoProtocol.Item item); }
    interface BooleanSupplier { boolean getAsBoolean(); }
}
