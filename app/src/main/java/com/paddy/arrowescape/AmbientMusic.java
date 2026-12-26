package com.paddy.arrowescape;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.util.Log;
import android.view.animation.AccelerateDecelerateInterpolator;
import java.io.IOException;

final class AmbientMusic {
    enum Track {
        ZEN("Relaxing Zen", R.raw.music_relaxing_zen),
        NEON("Neon Puzzle", R.raw.music_neon_puzzle),
        FOCUS("Focus Flow", R.raw.music_focus_flow);

        final String label;
        final int resource;

        Track(String label, int resource) {
            this.label = label;
            this.resource = resource;
        }

        static Track fromPreference(String key) {
            for (Track track : values()) if (track.name().equals(key)) return track;
            return ZEN;
        }
    }

    private final Context context;
    private MediaPlayer player;
    private ValueAnimator fade;
    private Track loadedTrack;
    private Track selectedTrack = Track.ZEN;
    private boolean prepared;
    private boolean enabled;
    private boolean foreground;
    private float targetGain;
    private float gain;

    AmbientMusic(Context context) {
        this.context = context.getApplicationContext();
    }

    void configure(Track track, boolean enabled, int volume) {
        selectedTrack = track;
        this.enabled = enabled;
        targetGain = .72f * (float) Math.pow(volume / 100f, 1.45);
        reconcile();
    }

    void setForeground(boolean foreground) {
        this.foreground = foreground;
        if (foreground) {
            reconcile();
        } else {
            cancelFade();
            pausePlayer();
        }
    }

    private void reconcile() {
        if (!foreground) return;
        if (player != null && loadedTrack != selectedTrack) {
            if (prepared && player.isPlaying()) {
                fadeTo(0f, 220, this::switchTrack);
            } else {
                switchTrack();
            }
            return;
        }
        if (!enabled || targetGain == 0f) {
            if (player != null && prepared && player.isPlaying()) fadeTo(0f, 240, this::pausePlayer);
            return;
        }
        if (player == null) {
            prepare();
        } else if (prepared) {
            if (!player.isPlaying()) {
                setGain(0f);
                player.start();
            }
            fadeTo(targetGain, 310, null);
        }
    }

    private void switchTrack() {
        closePlayer();
        if (foreground && enabled && targetGain > 0f) prepare();
    }

    private void prepare() {
        MediaPlayer next = new MediaPlayer();
        player = next;
        loadedTrack = selectedTrack;
        try (AssetFileDescriptor source = context.getResources().openRawResourceFd(loadedTrack.resource)) {
            if (source == null) throw new IOException("Unable to open music resource");
            next.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            // Read the PCM loop directly from the APK without copying it to disk.
            next.setDataSource(source.getFileDescriptor(), source.getStartOffset(), source.getLength());
            next.setOnErrorListener((failed, what, extra) -> {
                if (failed == player) {
                    Log.w("ArrowAudio", "Music playback error: " + what + "/" + extra);
                    closePlayer();
                }
                return true;
            });
            next.setOnPreparedListener(ready -> {
                if (ready != player) return;
                prepared = true;
                ready.setLooping(true);
                setGain(0f);
                reconcile();
            });
            next.prepareAsync();
        } catch (IOException | RuntimeException failure) {
            Log.w("ArrowAudio", "Unable to prepare " + selectedTrack.label, failure);
            closePlayer();
        }
    }

    private void fadeTo(float destination, long duration, Runnable finished) {
        cancelFade();
        if (Math.abs(gain - destination) < .001f) {
            setGain(destination);
            if (finished != null) finished.run();
            return;
        }
        ValueAnimator transition = ValueAnimator.ofFloat(gain, destination);
        fade = transition;
        transition.setDuration(duration);
        transition.setInterpolator(new AccelerateDecelerateInterpolator());
        transition.addUpdateListener(animation -> setGain((float) animation.getAnimatedValue()));
        transition.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (fade != transition) return;
                fade = null;
                if (finished != null) finished.run();
            }
        });
        transition.start();
    }

    private void pausePlayer() {
        if (!prepared) return;
        if (player.isPlaying()) player.pause();
        setGain(0f);
    }

    private void setGain(float value) {
        gain = value;
        if (player != null && prepared) player.setVolume(value, value);
    }

    private void cancelFade() {
        if (fade != null) {
            ValueAnimator previous = fade;
            fade = null;
            previous.cancel();
        }
    }

    private void closePlayer() {
        cancelFade();
        if (player != null) {
            player.release();
            player = null;
        }
        prepared = false;
        loadedTrack = null;
        gain = 0f;
    }

    void release() {
        foreground = false;
        closePlayer();
    }
}
