package com.paddy.arrowescape;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;

final class GameSounds {
    // Matches the source duration in AudioAssetGenerator.
    private static final int ESCAPE_MS = 160;
    private static final int[] RESOURCES = {
            R.raw.arrow_escape_water_drop, R.raw.arrow_wrong_move,
            R.raw.ui_click, R.raw.ui_coin, R.raw.ui_win, R.raw.ui_over
    };

    private final SparseIntArray samples = new SparseIntArray();
    private final SparseBooleanArray ready = new SparseBooleanArray();
    private final SparseIntArray streams = new SparseIntArray();
    private final SoundPool pool;
    private long escapeUntil;
    private boolean enabled;
    private boolean foreground;
    private float gain;

    GameSounds(Context context) {
        pool = new SoundPool.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setMaxStreams(3)
                .build();
        pool.setOnLoadCompleteListener((soundPool, sample, status) -> {
            if (status == 0) ready.put(sample, true);
        });
        for (int resource : RESOURCES) samples.put(resource, pool.load(context, resource, 1));
    }

    void configure(boolean enabled, int volume) {
        this.enabled = enabled;
        gain = volume / 100f;
        if (!enabled || volume == 0) stopAll();
    }

    void setForeground(boolean foreground) {
        this.foreground = foreground;
        if (!foreground) stopAll();
    }

    static float escapeRate(float animationMs) {
        // Keep the cue short at every supported animation speed.
        float fraction = Math.max(0f, Math.min(1f, (animationMs - 180f) / (670f - 180f)));
        return ESCAPE_MS / (130f + 45f * fraction);
    }

    void escape(float rate) {
        long now = SystemClock.uptimeMillis();
        if (now >= escapeUntil && play(R.raw.arrow_escape_water_drop, .27f, 1, rate)) {
            escapeUntil = now + (long) Math.ceil(ESCAPE_MS / rate);
        }
    }

    void play(int resource, float level) {
        int priority = resource == R.raw.ui_click || resource == R.raw.ui_coin ? 0 : 2;
        play(resource, level, priority, 1f);
    }

    private boolean play(int resource, float level, int priority, float rate) {
        int sample = samples.get(resource);
        if (!foreground || !enabled || gain <= 0f || !ready.get(sample)) return false;
        stop(resource);
        float volume = gain * level;
        int stream = pool.play(sample, volume, volume, priority, 0, rate);
        if (stream == 0) return false;
        streams.put(resource, stream);
        return true;
    }

    void stopEscape() {
        stop(R.raw.arrow_escape_water_drop);
        escapeUntil = 0;
    }

    private void stop(int resource) {
        int stream = streams.get(resource);
        if (stream == 0) return;
        pool.stop(stream);
        streams.delete(resource);
    }

    private void stopAll() {
        stopEscape();
        for (int i = 0; i < streams.size(); i++) pool.stop(streams.valueAt(i));
        streams.clear();
    }

    void release() {
        pool.setOnLoadCompleteListener(null);
        pool.release();
        ready.clear();
        streams.clear();
    }
}
