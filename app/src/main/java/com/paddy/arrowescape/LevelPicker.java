package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class LevelPicker {
    private static final int WIDTH = 344;
    private static final int HEIGHT = 420;
    private static final int COLUMNS = 5;
    private static final int LOCKED_LEVEL_TAPS = 5;
    private static final int PAGE_SIZE = COLUMNS * COLUMNS;
    private static final int LEVEL_COUNT = Puzzle.CLASSIC_LEVEL_COUNT;
    private static final int PAGE_COUNT = (LEVEL_COUNT + PAGE_SIZE - 1) / PAGE_SIZE;
    private static final int WHITE = 0xffffffff;
    private static final int BROWN = 0xff532209;
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private final MainActivity app;
    private final Progress progress;
    private final int selectedLevel;
    private final int width, height, viewportHeight;
    private final float scale;
    private final FrameLayout panel;
    private final int gridWidth;
    private GridPage visibleGrid, spareGrid;
    private final Button previous, next;
    private final PageDots dots;
    private int page;
    private int tappedLockedLevel, lockedLevelTaps;
    private boolean sliding;

    LevelPicker(MainActivity app, Progress progress, int selectedLevel, Runnable close) {
        this.app = app;
        this.progress = progress;
        this.selectedLevel = selectedLevel;
        android.content.res.Configuration config = app.getResources().getConfiguration();
        int maxWidth = app.dp(Math.min(500, Math.max(1, config.screenWidthDp - 20)));
        int availableHeight = app.dp(Math.max(1, config.screenHeightDp - 24));
        width = Math.min(maxWidth, Math.max(app.dp(320), availableHeight * WIDTH / HEIGHT));
        scale = width / (float) WIDTH;
        height = px(HEIGHT);
        viewportHeight = Math.min(height, availableHeight);

        panel = new FrameLayout(app);
        panel.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        add(new Artwork(), 0, 0, WIDTH, HEIGHT);
        TextView title = new TextView(app);
        title.setText("Select Level");
        title.setTextColor(WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, 23 * scale);
        title.setTypeface(BOLD);
        title.setGravity(Gravity.CENTER);
        title.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) title.setAccessibilityHeading(true);
        title.setShadowLayer(px(2), 0, px(2), 0xff460377);
        add(title, 72, 46, 200, 29);

        Button dismiss = control("×", "Close level picker", 28, 0xfffd7173, 0xffb7041e, close);
        add(dismiss, 304, 20, 38, 39);

        gridWidth = px(280);
        FrameLayout gridViewport = new FrameLayout(app);
        visibleGrid = new GridPage();
        spareGrid = new GridPage();
        spareGrid.setVisibility(View.INVISIBLE);
        gridViewport.addView(visibleGrid, new FrameLayout.LayoutParams(-1, -1));
        gridViewport.addView(spareGrid, new FrameLayout.LayoutParams(-1, -1));
        add(gridViewport, 32, 96, 280, 251);

        previous = control("◀", "Previous page", 17, 0xffb585ff, 0xff6134cf, () -> turnPage(page - 1));
        next = control("▶", "Next page", 17, 0xffe956f5, 0xff7d06a1, () -> turnPage(page + 1));
        add(previous, 85, 356, 44, 34);
        add(next, 215, 356, 44, 34);
        dots = new PageDots();
        add(dots, 134, 352, 76, 42);
        page = (selectedLevel - 1) / PAGE_SIZE;
        visibleGrid.bind(page);
        updatePageControls();
    }

    void showIn(Dialog dialog) {
        ScrollView scroll = new SwipeScroll();
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(panel, new ScrollView.LayoutParams(width, height));
        dialog.setContentView(scroll);
        if (!dialog.isShowing()) dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(0));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.60f);
            window.setLayout(width, viewportHeight);
        }
    }

    private void turnPage(int requestedPage) {
        if (sliding || requestedPage == page || requestedPage < 0 || requestedPage >= PAGE_COUNT) return;
        int direction = Integer.compare(requestedPage, page);
        lockedLevelTaps = 0;
        page = requestedPage;
        updatePageControls();
        sliding = true;
        GridPage outgoing = visibleGrid;
        GridPage incoming = spareGrid;
        incoming.bind(page);
        incoming.setTranslationX(direction * gridWidth);
        incoming.setVisibility(View.VISIBLE);
        incoming.bringToFront();
        outgoing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        DecelerateInterpolator easing = new DecelerateInterpolator();
        outgoing.animate().translationX(-direction * gridWidth).setDuration(220).setInterpolator(easing).start();
        incoming.animate().translationX(0).setDuration(220).setInterpolator(easing).withEndAction(() -> {
            outgoing.setVisibility(View.INVISIBLE);
            outgoing.setTranslationX(0);
            outgoing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            visibleGrid = incoming;
            spareGrid = outgoing;
            sliding = false;
        }).start();
    }

    private void updatePageControls() {
        previous.setEnabled(page > 0);
        previous.setAlpha(previous.isEnabled() ? 1f : .62f);
        next.setEnabled(page + 1 < PAGE_COUNT);
        next.setAlpha(next.isEnabled() ? 1f : .62f);
        dots.setContentDescription("Page " + (page + 1) + " of " + PAGE_COUNT + ", choose level range");
        dots.invalidate();
    }

    private void chooseRange() {
        if (sliding) return;
        String[] ranges = new String[PAGE_COUNT];
        for (int index = 0; index < PAGE_COUNT; index++) {
            ranges[index] = (index * PAGE_SIZE + 1) + "–" + Math.min(LEVEL_COUNT, (index + 1) * PAGE_SIZE);
        }
        app.showThemedDialog(app.themeDialogBuilder().setTitle("Level range")
                .setSingleChoiceItems(ranges, page, (dialog, index) -> {
                    dialog.dismiss();
                    turnPage(index);
                }).setNegativeButton("Cancel", null));
    }

    private Button control(String glyph, String description, int size, int top, int bottom, Runnable action) {
        Button button = app.button(glyph, action);
        configure(button, size);
        button.setTextColor(WHITE);
        button.setContentDescription(description);
        button.setBackground(chrome(top, bottom, 0xffebccff, 0xff682d9d, 18));
        button.setPadding(0, 0, 0, 0);
        button.setGravity(Gravity.CENTER);
        button.setElevation(px(3));
        return button;
    }

    private void configure(Button button, int size) {
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
        button.setTypeface(BOLD);
        button.setIncludeFontPadding(false);
        button.setMinimumHeight(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinWidth(0);
        button.setStateListAnimator(null);
    }

    private RippleDrawable chrome(int top, int bottom, int rim, int edge, int radius) {
        GradientDrawable outside = gradient(rim, edge, radius);
        GradientDrawable inside = gradient(top, bottom, radius - 2);
        LayerDrawable layered = new LayerDrawable(new android.graphics.drawable.Drawable[]{outside, inside});
        layered.setLayerInset(1, px(2), px(2), px(2), px(3));
        return new RippleDrawable(ColorStateList.valueOf(0x55ffffff), layered, null);
    }

    private GradientDrawable gradient(int top, int bottom, int radius) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        shape.setCornerRadius(px(radius));
        return shape;
    }

    private void add(View view, int x, int y, int w, int h) {
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(px(w), px(h), Gravity.TOP | Gravity.START);
        layout.setMarginStart(px(x));
        layout.topMargin = px(y);
        panel.addView(view, layout);
    }

    private int px(float value) {
        return Math.round(value * scale);
    }

    private final class SwipeScroll extends ScrollView {
        private final int touchSlop = ViewConfiguration.get(app).getScaledTouchSlop();
        private float downX, downY;
        private boolean tracking, swiping;

        SwipeScroll() {
            super(app);
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downX = event.getX();
                downY = event.getY();
                tracking = true;
                swiping = false;
                super.dispatchTouchEvent(event);
                return true;
            }

            if (action == MotionEvent.ACTION_POINTER_DOWN) tracking = false;
            float dx = event.getX() - downX;
            if (tracking && !swiping
                    && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
                float dy = event.getY() - downY;
                if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    swiping = true;
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                } else if (Math.abs(dy) > touchSlop) {
                    tracking = false;
                }
            }

            if (swiping) {
                if (tracking && action == MotionEvent.ACTION_UP
                        && Math.abs(dx) >= Math.max(2 * touchSlop, px(34))) {
                    turnPage(page + (dx < 0 ? 1 : -1));
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    tracking = false;
                    swiping = false;
                }
                return true;
            }
            return super.dispatchTouchEvent(event);
        }
    }

    private final class GridPage extends FrameLayout {
        private final Tile[] tiles = new Tile[PAGE_SIZE];

        GridPage() {
            super(app);
            for (int index = 0; index < tiles.length; index++) {
                Tile tile = new Tile();
                tiles[index] = tile;
                LayoutParams params = new LayoutParams(px(51), px(44), Gravity.TOP | Gravity.START);
                params.setMarginStart(px(4 + index % COLUMNS * 55));
                int row = index / COLUMNS;
                params.topMargin = px(5 + row * 49);
                addView(tile, params);
            }
        }

        void bind(int pageIndex) {
            int unlocked = progress.unlocked();
            for (int index = 0; index < tiles.length; index++) {
                int level = pageIndex * PAGE_SIZE + index + 1;
                tiles[index].setVisibility(level <= LEVEL_COUNT ? View.VISIBLE : View.INVISIBLE);
                if (level <= LEVEL_COUNT) tiles[index].bind(level, level > unlocked);
            }
        }
    }

    private final class Tile extends Button {
        private final Art art = new Art();
        private int level, stars;
        private boolean locked;

        Tile() {
            super(app);
            configure(this, 17);
            setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            setElevation(px(2));
            setOnClickListener(view -> {
                if (sliding) return;
                if (locked) {
                    if (tappedLockedLevel != level) {
                        tappedLockedLevel = level;
                        lockedLevelTaps = 0;
                    }
                    if (++lockedLevelTaps < LOCKED_LEVEL_TAPS) return;
                }
                lockedLevelTaps = 0;
                app.start(level);
            });
        }

        void bind(int level, boolean locked) {
            this.level = level;
            this.locked = locked;
            stars = progress.stars(level);
            boolean selected = level == selectedLevel;
            setText(Integer.toString(level));
            setTextColor(locked ? 0xff584974 : selected ? WHITE : BROWN);
            setBackground(locked ? chrome(0xffe5ddf2, 0xffc5b5de, 0xfffbf0ff, 0xffa894c0, 12)
                    : selected ? chrome(0xffc749f9, 0xff8512c5, 0xfffff189, 0xffe5a517, 12)
                    : chrome(0xfffff7e9, 0xffffd178, 0xfffff0cd, 0xffbd731c, 12));
            setPadding(0, px(5), 0, 0);
            setEnabled(true);
            setSelected(selected);
            setContentDescription("Level " + level + (locked ? ", locked"
                    : ", " + stars + " of 3 stars" + (selected ? ", current" : "")));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.scale(scale, scale);
            float x = getWidth() / (2f * scale);
            if (locked) {
                art.paint.setColor(0xff756388);
                art.paint.setStyle(Paint.Style.STROKE);
                art.paint.setStrokeWidth(1.4f);
                canvas.drawRoundRect(x - 2.4f, 27, x + 2.4f, 34, 2, 2, art.paint);
                art.paint.setStyle(Paint.Style.FILL);
                canvas.drawRoundRect(x - 4, 30.5f, x + 4, 37, 1.4f, 1.4f, art.paint);
            } else {
                for (int i = 0; i < 3; i++) art.star(canvas, x + (i - 1) * 11, 31, 5.2f, i < stars);
            }
            canvas.restore();
        }
    }

    private final class PageDots extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        PageDots() {
            super(app);
            setFocusable(true);
            setOnClickListener(view -> chooseRange());
        }

        @Override protected void onDraw(Canvas canvas) {
            int active = page == 0 ? 0 : page == PAGE_COUNT - 1 ? 2 : 1;
            for (int i = 0; i < 3; i++) {
                float x = getWidth() / 2f + px((i - 1) * 19);
                paint.setColor(i == active ? 0xffcd7c19 : 0xff6922ae);
                canvas.drawCircle(x, getHeight() / 2f, px(7), paint);
                paint.setColor(i == active ? 0xffffc746 : 0xffae58ed);
                canvas.drawCircle(x, getHeight() / 2f - px(1), px(5.8f), paint);
            }
        }

        @Override public CharSequence getAccessibilityClassName() {
            return Button.class.getName();
        }
    }

    private final class Artwork extends View {
        private final Art art = new Art();
        private final Path clip = new Path();
        private final int[] ribbonDirections = {1, -1};

        Artwork() {
            super(app);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.scale(scale, scale);
            art.box(c, 1, 36, 343, 416, 36, 0xff9a6dea, 0xff8e26d2);
            art.box(c, 4, 37, 340, 412, 34, 0xfff1ffff, 0xffffd4ff);
            clip.reset();
            clip.addRoundRect(9, 42, 335, 407, 29, 29, Path.Direction.CW);
            c.save();
            c.clipPath(clip);
            art.box(c, 8, 42, 336, 408, 0, 0xff44c1f7, 0xffe5d7ff);
            art.hill(c, 0xffbadffb, 0xffb9b7e6,
                    7, 228, 36, 186, 79, 239, 108, 219, 145, 278, 240, 271, 288, 210, 304, 221, 333, 184, 345, 222);
            art.hill(c, 0xff7caddb, 0xffb4d9d9,
                    7, 262, 28, 208, 87, 272, 141, 299, 208, 286, 276, 254, 333, 208, 345, 247);
            art.hill(c, 0xff88c572, 0xffe1ec9c,
                    0, 366, 45, 364, 105, 390, 173, 395, 237, 379, 308, 359, 344, 357);
            art.hill(c, 0xff9bd34a, 0xff55a51f,
                    0, 396, 48, 398, 103, 404, 168, 400, 231, 405, 299, 394, 344, 387);
            foliage(c, 14, 45, false);
            foliage(c, 330, 45, true);
            foliage(c, 14, 373, false);
            foliage(c, 330, 373, true);
            c.restore();

            for (int direction : ribbonDirections) {
                c.save();
                if (direction < 0) {
                    c.translate(WIDTH, 0);
                    c.scale(-1, 1);
                }
                art.polygon(58, 53, 87, 47, 115, 69, 107, 87, 63, 85, 70, 69);
                art.fill(c, 0xffd654f8, 0xff6307a6, 48, 88, 0xffaf49f8, 1.5f);
                c.restore();
            }
            art.box(c, 81, 40, 263, 87, 24, 0xff640895, 0xff4f0472);
            art.box(c, 80, 36, 264, 81, 23, 0xfff5a5ff, 0xffa82be6);
            art.box(c, 84, 39, 260, 78, 20, 0xffbc45f3, 0xff7a0eb3);
            for (int i = 0; i < 3; i++) {
                art.leaf(c, 96 + i * 2, 56 + i * 5, -35, 3, 0xffffed7b, 0xffe79818);
                art.leaf(c, 248 - i * 2, 56 + i * 5, 35, 3, 0xffffed7b, 0xffe79818);
            }
            art.star(c, 134, 30, 17, true);
            art.star(c, 210, 30, 17, true);
            art.star(c, 172, 23, 22, true);
            c.restore();
        }

        private void foliage(Canvas c, int x, int y, boolean mirror) {
            c.save();
            c.translate(x, y);
            if (mirror) c.scale(-1, 1);
            for (int i = 0; i < 8; i++) {
                int offset = i % 4 * 8;
                art.leaf(c, offset - 4, i < 4 ? 3 : 14,
                        -52 + i * 14, 11 + i % 3 * 2, 0xffc8ec39, 0xff21882e);
            }
            c.restore();
        }
    }

    private static final class Art {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        void box(Canvas c, float x, float y, float right, float bottom, float radius, int top, int end) {
            path.reset();
            path.addRoundRect(x, y, right, bottom, radius, radius, Path.Direction.CW);
            fill(c, top, end, y, bottom, 0, 0);
        }

        void hill(Canvas c, int top, int bottom, float... ridge) {
            path.reset();
            path.moveTo(ridge[0], ridge[1]);
            for (int i = 2; i < ridge.length; i += 2) path.lineTo(ridge[i], ridge[i + 1]);
            path.lineTo(WIDTH + 2, HEIGHT);
            path.lineTo(-2, HEIGHT);
            path.close();
            fill(c, top, bottom, ridge[1], HEIGHT, 0, 0);
        }

        void leaf(Canvas c, float x, float y, float angle, float size, int light, int dark) {
            c.save();
            c.rotate(angle, x, y);
            path.reset();
            path.moveTo(x, y - size);
            path.quadTo(x + size, y, x, y + size);
            path.quadTo(x - size, y, x, y - size);
            fill(c, light, dark, y - size, y + size, 0, 0);
            c.restore();
        }

        void polygon(float... points) {
            path.reset();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            path.close();
        }

        void star(Canvas c, float x, float y, float radius, boolean earned) {
            path.reset();
            for (int i = 0; i < 10; i++) {
                double angle = i * Math.PI / 5 - Math.PI / 2;
                float distance = i % 2 == 0 ? radius : radius * .53f;
                float sx = x + (float) Math.cos(angle) * distance;
                float sy = y + (float) Math.sin(angle) * distance;
                if (i == 0) path.moveTo(sx, sy);
                else path.lineTo(sx, sy);
            }
            path.close();
            fill(c, earned ? 0xfffff48c : 0xffc8bac6, earned ? 0xffffad0b : 0xffa08c9b,
                    y - radius, y + radius, earned ? 0xffd07a09 : 0xffa68e9d, radius * .12f);
        }

        void fill(Canvas c, int top, int bottom, float y, float end, int edge, float stroke) {
            paint.setColor(WHITE);
            paint.setShader(new LinearGradient(0, y, 0, end, top, bottom, Shader.TileMode.CLAMP));
            c.drawPath(path, paint);
            paint.setShader(null);
            if (stroke > 0) {
                paint.setColor(edge);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(stroke);
                c.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
    }
}
