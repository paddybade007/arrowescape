package com.paddy.ropeescape.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SoundManager {
    private static final String TAG = "SoundManager";
    private static final int SAMPLE_RATE = 22050;

    private enum Cue {
        POP(95), PICKUP(100), SNAP(125), WRAP(140), RELEASE(250), PENALTY(180), WIN(730);

        final int durationMs;

        Cue(int durationMs) {
            this.durationMs = durationMs;
        }
    }

    private final ExecutorService audio = Executors.newSingleThreadExecutor();
    private final Map<Cue, AudioTrack> tracks = new EnumMap<>(Cue.class);
    private volatile boolean soundEnabled = true;
    private volatile boolean paused;
    private boolean closed;

    public void setSoundEnabled(boolean enabled) {
        soundEnabled = enabled;
        if (!enabled) submit(this::stopTracks);
    }

    public void resume() {
        paused = false;
    }

    public void pause() {
        paused = true;
        submit(this::stopTracks);
    }

    public synchronized void release() {
        if (closed) return;
        closed = true;
        paused = true;
        audio.execute(() -> {
            for (AudioTrack track : tracks.values()) track.release();
            tracks.clear();
        });
        audio.shutdown();
    }

    public void playPopSound() { play(Cue.POP); }
    public void playPickupSound() { play(Cue.PICKUP); }
    public void playSnapSound() { play(Cue.SNAP); }
    public void playWrapSound() { play(Cue.WRAP); }
    public void playReleaseSound() { play(Cue.RELEASE); }
    public void playPenaltySound() { play(Cue.PENALTY); }
    public void playWinSound() { play(Cue.WIN); }

    private synchronized void submit(Runnable task) {
        if (!closed) audio.execute(task);
    }

    private void play(Cue cue) {
        if (!soundEnabled || paused) return;
        submit(() -> {
            if (!soundEnabled || paused) return;
            try {
                AudioTrack track = tracks.get(cue);
                if (track == null) {
                    track = createTrack(cue);
                    tracks.put(cue, track);
                } else {
                    track.stop();
                    track.reloadStaticData();
                }
                track.play();
            } catch (RuntimeException error) {
                Log.w(TAG, "Unable to play " + cue, error);
                AudioTrack track = tracks.remove(cue);
                if (track != null) track.release();
            }
        });
    }

    private void stopTracks() {
        for (AudioTrack track : tracks.values()) {
            if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) track.stop();
        }
    }

    private AudioTrack createTrack(Cue cue) {
        short[] samples = createSamples(cue);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setBufferSizeInBytes(samples.length * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build();
        try {
            if (track.write(samples, 0, samples.length) != samples.length) {
                throw new IllegalStateException("Audio buffer was not fully written");
            }
            return track;
        } catch (RuntimeException error) {
            track.release();
            throw error;
        }
    }

    private short[] createSamples(Cue cue) {
        float[] mix = new float[SAMPLE_RATE * cue.durationMs / 1000];
        switch (cue) {
            case POP:
                pluck(mix, 0, 92, 480, 700, 0.24f);
                break;
            case PICKUP:
                pluck(mix, 0, 95, 340, 590, 0.24f);
                break;
            case SNAP:
                pluck(mix, 0, 112, 590, 310, 0.25f);
                pluck(mix, 0, 62, 165, 114, 0.19f);
                break;
            case WRAP:
                pluck(mix, 0, 132, 260, 410, 0.20f);
                pluck(mix, 23, 104, 392, 483, 0.15f);
                break;
            case RELEASE:
                pluck(mix, 0, 215, 392, 524, 0.25f);
                pluck(mix, 54, 190, 659, 659, 0.22f);
                break;
            case PENALTY:
                pluck(mix, 0, 166, 330, 226, 0.25f);
                pluck(mix, 24, 150, 204, 174, 0.13f);
                break;
            case WIN:
                pluck(mix, 0, 280, 523, 523, 0.28f);
                pluck(mix, 83, 310, 659, 659, 0.24f);
                pluck(mix, 164, 350, 784, 784, 0.24f);
                pluck(mix, 256, 470, 1047, 1047, 0.25f);
                pluck(mix, 256, 430, 523, 523, 0.14f);
                break;
        }
        short[] samples = new short[mix.length];
        for (int i = 0; i < mix.length; i++) {
            samples[i] = (short) (Math.max(-1f, Math.min(1f, mix[i])) * Short.MAX_VALUE);
        }
        return samples;
    }

    private void pluck(float[] mix, int delayMs, int durationMs, float startHz, float endHz, float gain) {
        int start = SAMPLE_RATE * delayMs / 1000;
        int duration = Math.min(mix.length - start, SAMPLE_RATE * durationMs / 1000);
        int attack = SAMPLE_RATE / 150;
        double phase = 0.0;
        for (int i = 0; i < duration; i++) {
            float progress = i / (float) duration;
            float frequency = startHz + (endHz - startHz) * progress;
            phase += 2.0 * Math.PI * frequency / SAMPLE_RATE;
            double envelope = Math.min(1f, i / (float) attack) * Math.exp(-3.7 * progress) * (1f - progress);
            double signal = Math.sin(phase) + 0.22 * Math.sin(phase * 2) + 0.08 * Math.sin(phase * 3);
            mix[start + i] += (float) (gain * envelope * signal);
        }
    }
}