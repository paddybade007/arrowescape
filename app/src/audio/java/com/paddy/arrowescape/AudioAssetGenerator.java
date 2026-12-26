package com.paddy.arrowescape;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Random;

/** Renders the game's original compositions and sound design as mono PCM WAVs. */
public final class AudioAssetGenerator {
    private static final int SAMPLE_RATE = 24_000;
    private static final double TAU = 2 * Math.PI;

    private AudioAssetGenerator() {}

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        write(out, "arrow_escape_water_drop", escapeWaterDrop(), .80);
        if (args.length > 1 && args[1].equals("--escape-only")) return;
        write(out, "arrow_wrong_move", wrongMove(), .63);
        write(out, "ui_click", click(), .54);
        write(out, "ui_win", victory(), .73);
        write(out, "ui_over", gameOver(), .59);
        write(out, "music_relaxing_zen", relaxingZen(), .66);
        write(out, "music_neon_puzzle", neonPuzzle(), .66);
        write(out, "music_focus_flow", focusFlow(), .66);
    }

    private static double[] escapeWaterDrop() {
        double duration = .160;
        double[] clip = buffer(duration);
        Random random = new Random(1470);
        double splash = 0;
        for (int i = 0; i < clip.length; i++) {
            double t = i / (double) SAMPLE_RATE;
            splash += .36 * (2 * random.nextDouble() - 1 - splash);
            // A short surface splash followed by the rising resonance of the trapped bubble.
            double phase = TAU * (1160 * t + 640 * .018 * Math.expm1(-t / .018));
            double bubble = Math.sin(phase) * Math.exp(-t / .035)
                    + .18 * Math.sin(2.17 * phase) * Math.exp(-t / .014);
            clip[i] = (bubble + .48 * splash * Math.exp(-t / .007))
                    * envelope(t, duration, .004, .028);
        }
        return clip;
    }

    private static double[] wrongMove() {
        double[] clip = buffer(.253);
        bend(clip, .005, .129, 342, 179, .39);
        bend(clip, .089, .145, 299, 193, .21);
        return clip;
    }

    private static double[] click() {
        double[] clip = buffer(.068);
        bend(clip, 0, .045, 1220, 840, .25);
        bend(clip, .008, .055, 455, 290, .22);
        return clip;
    }

    private static double[] victory() {
        double[] clip = buffer(1.38);
        int[] notes = {67, 71, 74, 76, 79};
        for (int i = 0; i < notes.length; i++) {
            note(clip, .105 * i, i == notes.length - 1 ? .88 : .57, notes[i], .19, Voice.BELL);
        }
        chord(clip, .43, .90, new int[]{55, 62, 71, 74}, .049, Voice.PAD);
        return clip;
    }

    private static double[] gameOver() {
        double[] clip = buffer(.93);
        note(clip, .008, .44, 69, .20, Voice.KEY);
        note(clip, .155, .44, 65, .17, Voice.KEY);
        note(clip, .31, .60, 62, .15, Voice.KEY);
        note(clip, .32, .58, 50, .075, Voice.PAD);
        return clip;
    }

    private static double[] relaxingZen() {
        double beat = 60d / 58;
        int[][] harmony = {{50, 57, 62, 65, 69}, {46, 53, 60, 62, 65}, {41, 53, 57, 60, 67},
                {48, 55, 62, 64, 67}, {50, 57, 62, 65, 72}, {43, 55, 58, 62, 69},
                {46, 53, 60, 62, 69}, {45, 57, 60, 64, 67}};
        int[][] melody = {{77, 81, 76}, {74, 77, 72}, {72, 76, 79}, {74, 76, 79},
                {81, 84, 79}, {77, 74, 70}, {72, 77, 81}, {76, 74, 72}};
        double[] mix = buffer(harmony.length * 4 * beat);
        for (int bar = 0; bar < harmony.length; bar++) {
            double start = bar * 4 * beat;
            chord(mix, start - .57, 5.11 * beat, harmony[bar], .078, Voice.PAD);
            for (int i = 0; i < melody[bar].length; i++) {
                note(mix, start + new double[]{.62, 1.72, 3.09}[i] * beat,
                        1.95 * beat, melody[bar][i], i == 1 ? .071 : .092, Voice.BELL);
            }
            note(mix, start + 2.46 * beat, 1.50 * beat, harmony[bar][3], .065, Voice.KEY);
        }
        echo(mix, beat * .73, .20, .075);
        return mix;
    }

    private static double[] neonPuzzle() {
        double beat = 60d / 94;
        int[][] harmony = {{45, 57, 60, 64, 71}, {41, 57, 60, 64, 67}, {48, 55, 59, 62, 64}, {43, 55, 57, 62, 69},
                {45, 57, 60, 64, 72}, {41, 53, 57, 60, 67}, {40, 52, 55, 59, 62}, {43, 55, 59, 62, 69},
                {38, 53, 57, 60, 64}, {41, 53, 57, 60, 65}, {43, 55, 59, 62, 69}, {40, 52, 56, 59, 62}};
        double[] mix = buffer(harmony.length * 4 * beat);
        int[] arp = {1, 3, 2, 4, 3, 2, 4, 3};
        Random random = new Random(92842);
        for (int bar = 0; bar < harmony.length; bar++) {
            double start = bar * 4 * beat;
            int[] chord = harmony[bar];
            chord(mix, start - .23, 4.82 * beat, Arrays.copyOfRange(chord, 1, chord.length), .068, Voice.PAD);
            for (int i = 0; i < arp.length; i++) {
                double offset = i * .5 + (i % 2 == 0 ? 0 : .045);
                int pitch = chord[arp[(i + bar % 3) % arp.length]] + (i % 4 == 1 ? 12 : 0);
                note(mix, start + offset * beat, .79 * beat, pitch, i % 2 == 0 ? .099 : .065, Voice.PLUCK);
            }
            note(mix, start, 1.35 * beat, chord[0] - 12, .145, Voice.BASS);
            note(mix, start + 2.5 * beat, .9 * beat, chord[0] - 12, .108, Voice.BASS);
            drum(mix, start, .083, true, random);
            drum(mix, start + 2 * beat, .054, true, random);
            for (int i = 1; i < 4; i++) drum(mix, start + (i + .5) * beat, .019, false, random);
        }
        echo(mix, beat * .75, .18, .064);
        return mix;
    }

    private static double[] focusFlow() {
        double beat = 60d / 82;
        int[][] harmony = {{48, 55, 60, 64, 69}, {47, 55, 59, 62, 67}, {45, 52, 57, 60, 64}, {41, 53, 57, 60, 67},
                {48, 55, 60, 64, 71}, {43, 55, 59, 62, 69}, {45, 55, 60, 64, 69}, {38, 53, 57, 60, 64},
                {41, 53, 57, 60, 65}, {40, 52, 55, 59, 62}, {38, 57, 60, 64, 65}, {43, 55, 60, 62, 69}};
        double[] mix = buffer(harmony.length * 4 * beat);
        double[] pattern = {.25, .98, 1.59, 2.18, 2.87, 3.52};
        Random random = new Random(5630);
        for (int bar = 0; bar < harmony.length; bar++) {
            double start = bar * 4 * beat;
            int[] chord = harmony[bar];
            note(mix, start, 1.5 * beat, chord[0], .142, Voice.BASS);
            note(mix, start + 2 * beat, 1.66 * beat, chord[1] - 12, .092, Voice.BASS);
            for (int i = 0; i < pattern.length; i++) {
                int voice = 1 + (bar % 2 + i) % 4;
                int pitch = chord[voice] + (i == 4 ? 12 : 0);
                note(mix, start + pattern[i] * beat, 1.3 * beat, pitch, i % 3 == 0 ? .13 : .074, Voice.KEY);
            }
            chord(mix, start + 1.57 * beat, 2.42 * beat, Arrays.copyOfRange(chord, 1, 4), .047, Voice.PAD);
            drum(mix, start, .068, true, random);
            drum(mix, start + 2 * beat, .053, true, random);
            drum(mix, start + 1.03 * beat, .033, false, random);
            drum(mix, start + 3.04 * beat, .038, false, random);
        }
        echo(mix, beat * .50, .14, .045);
        return mix;
    }

    private enum Voice { PAD, KEY, BELL, PLUCK, BASS }

    private static void chord(double[] mix, double start, double length, int[] pitches, double gain, Voice voice) {
        for (int pitch : pitches) note(mix, start, length, pitch, gain, voice);
    }

    private static void note(double[] mix, double start, double duration, int pitch, double gain, Voice voice) {
        int offset = Math.floorMod((int) Math.round(start * SAMPLE_RATE), mix.length);
        int count = (int) (duration * SAMPLE_RATE);
        double hz = 440 * Math.pow(2, (pitch - 69) / 12d);
        double angular = TAU * hz;
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            double phase = angular * t;
            double env;
            double sample;
            switch (voice) {
                case PAD -> {
                    env = envelope(t, duration, .86, 1.27);
                    sample = .63 * Math.sin(phase) + .27 * Math.sin(phase * 1.003 + .19)
                            + .10 * Math.sin(phase * 2 + .22 * Math.sin(t * 2.1));
                }
                case KEY -> {
                    env = envelope(t, duration, .012, .28) * Math.exp(-2.4 * t);
                    sample = Math.sin(phase) + .22 * Math.sin(phase * 2.005) * Math.exp(-4.1 * t)
                            + .08 * Math.sin(phase * 3.011) * Math.exp(-7 * t);
                }
                case BELL -> {
                    env = envelope(t, duration, .013, .37);
                    sample = .83 * Math.sin(phase) * Math.exp(-1.52 * t)
                            + .16 * Math.sin(phase * 2.003) * Math.exp(-4.2 * t)
                            + .065 * Math.sin(phase * 3.01) * Math.exp(-5.8 * t);
                }
                case PLUCK -> {
                    env = envelope(t, duration, .024, .23) * Math.exp(-3.15 * t);
                    sample = Math.sin(phase + .36 * Math.sin(phase * 2) * Math.exp(-8 * t))
                            + .11 * Math.sin(phase * 2.01);
                }
                case BASS -> {
                    env = envelope(t, duration, .044, .29) * Math.exp(-.87 * t);
                    sample = .83 * Math.sin(phase) + .17 * Math.sin(phase * 2);
                }
                default -> throw new AssertionError(voice);
            }
            mix[(offset + i) % mix.length] += gain * env * sample;
        }
    }

    private static void bend(double[] mix, double offset, double length, double from, double to, double gain) {
        int start = (int) (offset * SAMPLE_RATE);
        int count = Math.min(mix.length - start, (int) (length * SAMPLE_RATE));
        for (int i = 0; i < count; i++) {
            double t = i / (double) SAMPLE_RATE;
            double phase = TAU * (from * t + (to - from) * t * t / (2 * length));
            double env = envelope(t, length, .0045, length * .54) * Math.exp(-t * 18);
            mix[start + i] += gain * env * (Math.sin(phase) + .12 * Math.sin(phase * 2));
        }
    }

    private static void drum(double[] mix, double start, double gain, boolean low, Random random) {
        int offset = (int) (start * SAMPLE_RATE);
        double length = low ? .16 : .105;
        double filter = 0;
        for (int i = 0; i < length * SAMPLE_RATE; i++) {
            double t = i / (double) SAMPLE_RATE;
            double sample;
            if (low) {
                sample = Math.sin(TAU * (49 * t + 3.1 * (1 - Math.exp(-t * 24)))) * Math.exp(-t * 23);
            } else {
                double noise = random.nextDouble() * 2 - 1;
                filter += .25 * (noise - filter);
                sample = filter * Math.exp(-t * 32);
            }
            mix[(offset + i) % mix.length] += gain * sample * envelope(t, length, .006, .043);
        }
    }

    private static void echo(double[] mix, double delay, double first, double second) {
        int frames = (int) Math.round(delay * SAMPLE_RATE);
        double[] dry = mix.clone();
        for (int i = 0; i < mix.length; i++) {
            mix[(i + frames) % mix.length] += first * dry[i];
            mix[(i + frames * 2) % mix.length] += second * dry[i];
        }
    }

    private static double envelope(double t, double duration, double attack, double release) {
        return smooth(Math.min(1, t / attack)) * smooth(Math.max(0, Math.min(1, (duration - t) / release)));
    }

    private static double smooth(double v) { return v * v * (3 - 2 * v); }

    private static double[] buffer(double seconds) {
        return new double[(int) Math.round(seconds * SAMPLE_RATE)];
    }

    private static void write(Path directory, String name, double[] clip, double peak) throws IOException {
        double max = 0;
        for (double value : clip) max = Math.max(max, Math.abs(value));
        if (max == 0) throw new IllegalArgumentException("Silent clip " + name);
        Path output = directory.resolve(name + ".wav");
        try (DataOutputStream wave = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(output)))) {
            wave.writeBytes("RIFF");
            littleInt(wave, 36 + clip.length * 2);
            wave.writeBytes("WAVEfmt ");
            littleInt(wave, 16);
            littleShort(wave, 1);
            littleShort(wave, 1);
            littleInt(wave, SAMPLE_RATE);
            littleInt(wave, SAMPLE_RATE * 2);
            littleShort(wave, 2);
            littleShort(wave, 16);
            wave.writeBytes("data");
            littleInt(wave, clip.length * 2);
            for (double sample : clip) littleShort(wave, (int) Math.round(sample * peak * 32767 / max));
        }
        System.out.printf(java.util.Locale.ROOT, "%s %.3fs %,d bytes%n",
                output.getFileName(), clip.length / (double) SAMPLE_RATE, Files.size(output));
    }

    private static void littleInt(DataOutputStream out, int value) throws IOException {
        out.writeInt(Integer.reverseBytes(value));
    }

    private static void littleShort(DataOutputStream out, int value) throws IOException {
        out.writeShort(Short.reverseBytes((short) value));
    }
}
