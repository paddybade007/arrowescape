package com.paddy.arrowescape;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.WindowInsets;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.Properties;

/** Captures real game windows from an opt-in, separately installed debug app. */
public final class StoreScreenshotCapture extends Instrumentation {
    private MainActivity app;
    private File output;
    private final Properties frames = new Properties();

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle status = new Bundle();
        try {
            Context context = getTargetContext();
            if (!context.getPackageName().endsWith(".storecapture")) {
                throw new IllegalStateException("Use the isolated Store Capture APK.");
            }
            output = new File(context.getExternalFilesDir(null), "store-frames");
            if (!output.isDirectory() && !output.mkdirs()) throw new IOException("Cannot create " + output);
            getUiAutomation();
            context.getSharedPreferences("progress", Context.MODE_PRIVATE).edit().clear()
                    .putBoolean("sound", false).putBoolean("musicEnabled", false).commit();
            Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            app = (MainActivity) startActivitySync(intent);
            captureAll();
            try (Writer writer = Files.newBufferedWriter(new File(output, "frames.properties").toPath(),
                    StandardCharsets.UTF_8)) {
                frames.store(writer, "Device capture coordinates");
            }
            status.putString("stream", "\nCaptured 14 game frames in " + output + "\n");
            finish(-1, status);
        } catch (Exception | AssertionError error) {
            status.putString("stream", "\n" + android.util.Log.getStackTraceString(error));
            finish(0, status);
        }
    }

    private void captureAll() throws IOException {
        launch(Progress.Mode.CLASSIC, 8, GameStyle.NEON_THEME, ArrowColorMode.GLOSSY_NEON);
        captureEscape("hero", .15f);

        launch(Progress.Mode.CLASSIC, 1, GameStyle.NEON_THEME, ArrowColorMode.GLOSSY_NEON);
        captureEscape("mechanics", .32f);
        awaitMove();
        capture("mechanics_after");

        launch(Progress.Mode.CLASSIC, 64, GameStyle.NEON_THEME, ArrowColorMode.GLOSSY_NEON);
        capture("advanced");

        launch(Progress.Mode.CLASSIC, 5, GameStyle.NEON_THEME, ArrowColorMode.GLOSSY_NEON);
        capture("heart");
        launch(Progress.Mode.CLASSIC, 15, 7, ArrowColorMode.COLORFUL);
        capture("butterfly");
        launch(Progress.Mode.CLASSIC, 20, 9, ArrowColorMode.COLORFUL);
        capture("star");

        launch(Progress.Mode.CLASSIC, 8, 0, ArrowColorMode.THEME);
        capture("light");
        launch(Progress.Mode.CLASSIC, 8, 1, ArrowColorMode.THEME);
        capture("dark");
        launch(Progress.Mode.CLASSIC, 8, 3, ArrowColorMode.THEME);
        capture("pastel");

        launch(Progress.Mode.ZEN, 3, 8, ArrowColorMode.THEME);
        captureEscape("zen", .18f);

        launch(Progress.Mode.CLASSIC, 1, GameStyle.NEON_THEME, ArrowColorMode.GLOSSY_NEON);
        SystemClock.sleep(6500);
        while (app.puzzle.remaining() > 0) {
            runOnMainSync(() -> app.select(clearArrow()));
            awaitMove();
        }
        capture("rewards");
        runOnMainSync(() -> {
            try {
                java.lang.reflect.Field field = MainActivity.class.getDeclaredField("levelClearedDialog");
                field.setAccessible(true);
                ((LevelClearedDialog) field.get(app)).dismiss();
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        });
        launch(Progress.Mode.CLASSIC, 8, GameStyle.NEON_THEME, ArrowColorMode.GLOSSY_NEON);
        ThemeSelectionDialog picker = new ThemeSelectionDialog(app);
        runOnMainSync(picker::show);
        capture("theme_picker");
        runOnMainSync(picker::openArrowStyles);
        capture("arrow_styles");
    }

    private void launch(Progress.Mode mode, int level, int theme, ArrowColorMode arrows) {
        runOnMainSync(() -> {
            app.getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
            app.getWindow().getInsetsController().setSystemBarsBehavior(
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            app.applyThemeSelection(new ThemeManager.Selection(theme, arrows, 0xff357cf5, 0, true));
            app.launch(mode, level);
        });
        long deadline = SystemClock.uptimeMillis() + 8000;
        boolean[] ready = {false};
        while (!ready[0] && SystemClock.uptimeMillis() < deadline) {
            settle();
            runOnMainSync(() -> ready[0] = app.hasWindowFocus() && app.board.step > 0f);
        }
        if (!ready[0]) throw new IllegalStateException("Game window did not become visible for " + mode + " " + level);
    }

    private Puzzle.Arrow clearArrow() {
        return app.puzzle.arrows.stream().filter(arrow -> !arrow.gone && app.puzzle.clear(arrow))
                .max(Comparator.comparingInt(arrow -> arrow.cells.size())).orElseThrow();
    }

    private void captureEscape(String name, float timeFraction) throws IOException {
        android.animation.ValueAnimator[] animation = new android.animation.ValueAnimator[1];
        runOnMainSync(() -> {
            Puzzle.Arrow arrow = clearArrow();
            int[] origin = new int[2];
            app.board.getLocationOnScreen(origin);
            Puzzle.Cell head = arrow.cells.get(0);
            frames.setProperty(name + ".motion", (origin[0] + app.board.ox + head.column * app.board.step)
                    + "," + (origin[1] + app.board.oy + head.row * app.board.step)
                    + "," + arrow.dx + "," + arrow.dy + "," + app.board.step);
            app.select(arrow);
            try {
                // Pause the actual animator for one frame so the capture timing is repeatable.
                java.lang.reflect.Field field = app.board.getClass().getDeclaredField("escapeAnimator");
                field.setAccessible(true);
                animation[0] = (android.animation.ValueAnimator) field.get(app.board);
                animation[0].pause();
                animation[0].setCurrentFraction(timeFraction);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        });
        try {
            capture(name);
        } finally {
            runOnMainSync(animation[0]::resume);
            awaitMove();
        }
    }

    private void awaitMove() {
        long deadline = SystemClock.uptimeMillis() + 4000;
        boolean[] moving = {true};
        while (moving[0] && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(65);
            runOnMainSync(() -> moving[0] = app.busy && app.puzzle.remaining() > 0);
        }
        if (moving[0]) throw new IllegalStateException("Arrow animation did not finish");
    }

    private void settle() {
        waitForIdleSync();
        SystemClock.sleep(330);
    }

    private void capture(String name) throws IOException {
        settle();
        runOnMainSync(() -> {
            Rect board = new Rect();
            app.board.getGlobalVisibleRect(board);
            frames.setProperty(name + ".board", bounds(board));
            int[] origin = new int[2];
            app.board.getLocationOnScreen(origin);
            float step = app.board.step;
            float padding = step * .76f;
            float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
            for (Puzzle.Arrow arrow : app.puzzle.arrows) {
                for (Puzzle.Cell cell : arrow.cells) {
                    float x = origin[0] + app.board.ox + step * cell.column;
                    float y = origin[1] + app.board.oy + step * cell.row;
                    minX = Math.min(minX, x);
                    minY = Math.min(minY, y);
                    maxX = Math.max(maxX, x);
                    maxY = Math.max(maxY, y);
                }
            }
            Rect puzzle = new Rect((int) (minX - padding), (int) (minY - padding),
                    (int) (maxX + padding), (int) (maxY + padding));
            if (!puzzle.intersect(board)) puzzle.set(board);
            frames.setProperty(name + ".puzzle", bounds(puzzle));
        });
        android.view.accessibility.AccessibilityNodeInfo active = getUiAutomation().getRootInActiveWindow();
        if (active != null && !getTargetContext().getPackageName().contentEquals(active.getPackageName())) {
            throw new IOException("Unexpected window for " + name + ": " + active.getPackageName());
        }
        Bitmap bitmap = getUiAutomation().takeScreenshot();
        if (bitmap == null) throw new IOException("No screenshot available for " + name);
        try (FileOutputStream stream = new FileOutputStream(new File(output, name + ".png"))) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new IOException(name);
        } finally {
            bitmap.recycle();
        }
    }

    private static String bounds(Rect rect) {
        return rect.left + "," + rect.top + "," + rect.right + "," + rect.bottom;
    }
}


[System Notification] Background shell session 'shell-20' (`adb -s emulator-5568 shell settings put global hide_error_dialogs 1...`) finished with exit status 0. Full output was saved to `C:\Users\pradip bade\.android\studio\agent\conversations\ArrowEscape-39aa55d9172325a3695206d2398552\a586876c-d108-4938-b56f-a09a7131c8d5\session\agent\shell-logs\shell-20.log`. Call `interact_shell` with `sessionId="shell-20"` and `action="status"` if you need to inspect its final output.