package com.paddy.arrowescape;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

final class AmbientMusic {
    private static final int RATE = 16000;
    private static final int BAR = RATE * 2;
    private static final int[][] CHORDS = {{48, 55, 60, 64}, {45, 52, 57, 60},
            {41, 48, 53, 57}, {43, 50, 55, 59}};
    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioTrack track;
    private boolean preparing;
    private boolean wanted;
    private boolean released;

    void setActive(boolean active) {
        wanted = active;
        if (released) return;
        if (track != null) {
            if (active) track.play();
            else if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.pause();
        } else if (active && !preparing) {
            preparing = true;
            new Thread(() -> {
                AudioTrack prepared = prepare();
                main.post(() -> {
                    preparing = false;
                    if (released) {
                        if (prepared != null) prepared.release();
                        return;
                    }
                    track = prepared;
                    if (wanted && track != null) track.play();
                });
            }, "ArrowEscapeMusic").start();
        }
    }

    private static AudioTrack prepare() {
        short[] data = new short[BAR * CHORDS.length];
        for (int bar = 0; bar < CHORDS.length; bar++) {
            for (int voice = 0; voice < CHORDS[bar].length; voice++) {
                double frequency = 440 * Math.pow(2, (CHORDS[bar][voice] - 69) / 12.0);
                int delay = voice * 2100;
                for (int i = delay; i < BAR; i++) {
                    int local = i - delay;
                    double seconds = local / (double) RATE;
                    double wave = Math.sin(2 * Math.PI * seconds * frequency)
                            + .14 * Math.sin(4 * Math.PI * seconds * frequency);
                    double envelope = Math.min(1, local / 1000.0) * Math.min(1, (BAR - i) / 5000.0)
                            * Math.exp(-seconds * 1.4);
                    data[bar * BAR + i] += (short) (900 * wave * envelope);
                }
            }
        }
        AudioTrack prepared = null;
        try {
            prepared = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setSampleRate(RATE).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.length * 2).build();
            if (prepared.write(data, 0, data.length) != data.length
                    || prepared.setLoopPoints(0, data.length, -1) != AudioTrack.SUCCESS) {
                prepared.release();
                return null;
            }
            prepared.setVolume(.22f);
            return prepared;
        } catch (IllegalArgumentException | IllegalStateException failure) {
            if (prepared != null) prepared.release();
            return null;
        }
    }

    void release() {
        released = true;
        if (track != null) {
            track.release();
            track = null;
        }
    }
}
