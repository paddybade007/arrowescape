package com.paddy.ropeescape;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.function.IntConsumer;

final class LevelMapDialog extends Dialog {
    private static final int NIGHT = 0xFF101522;
    private static final int TEXT = 0xFFF5F6FF;
    private static final int LOCKED_TRACK = 0xFF5B657C;
    private static final int OPEN_TRACK = 0xFFAA76EE;
    private static final float[] NODE_POSITIONS = {0.35f, 0.38f, 0.50f, 0.40f, 0.50f};

    private final int[] levels;
    private final int currentLevel;
    private final int unlocked;
    private final IntConsumer onLevelSelected;
    private final Runnable onSettings;
    private int lastLockedLevel = -1;
    private int lockedTaps;
    private int navigationInset;

    LevelMapDialog(Context context, int[] levels, int currentLevel, int unlocked,
                   IntConsumer onLevelSelected, Runnable onSettings) {
        super(context);
        this.levels = levels;
        this.currentLevel = currentLevel;
        this.unlocked = unlocked;
        this.onLevelSelected = onLevelSelected;
        this.onSettings = onSettings;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            window.setBackgroundDrawable(new ColorDrawable(NIGHT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
            bars.setAppearanceLightStatusBars(false);
            bars.setAppearanceLightNavigationBars(false);
        }

        FrameLayout root = new FrameLayout(getContext());
        ImageView scenery = new ImageView(getContext());
        scenery.setImageResource(R.drawable.level_map_backdrop);
        scenery.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scenery.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(scenery, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(getContext());
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = makeHeader();
        content.addView(header, new LinearLayout.LayoutParams(-1, -2));

        RecyclerView track = new RecyclerView(getContext());
        track.setId(View.generateViewId());
        track.setItemAnimator(null);
        track.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayoutManager layout = new LinearLayoutManager(getContext(), RecyclerView.VERTICAL, true);
        track.setLayoutManager(layout);
        LevelAdapter adapter = new LevelAdapter();
        track.setAdapter(adapter);
        track.addItemDecoration(new TrackLine());
        content.addView(track, new LinearLayout.LayoutParams(-1, 0, 1));

        track.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            int height = b - t;
            if (height != oldB - oldT) sizeTrack(track, layout, adapter);
        });
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int side = Math.max(safe.left, safe.right);
            content.setPadding(side, 0, side, 0);
            header.setPadding(dp(22), safe.top + dp(8), dp(22), dp(3));
            if (navigationInset != safe.bottom) {
                navigationInset = safe.bottom;
                sizeTrack(track, layout, adapter);
            }
            return insets;
        });
        setContentView(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        Window window = getWindow();
        if (window != null) window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout makeHeader() {
        LinearLayout header = new LinearLayout(getContext());
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(22), dp(8), dp(22), dp(3));
        header.addView(headerIcon(R.drawable.ic_rank_back, "Back to game", this::dismiss),
                new LinearLayout.LayoutParams(dp(48), dp(48)));

        FrameLayout center = new FrameLayout(getContext());
        TextView title = new TextView(getContext());
        title.setText("LEVELS");
        title.setTextSize(24);
        title.setTextColor(TEXT);
        title.setTypeface(null, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setBackgroundResource(R.drawable.bg_level_map_title);
        ViewCompat.setAccessibilityHeading(title, true);
        int screenWidth = getContext().getResources().getDisplayMetrics().widthPixels;
        int titleWidth = Math.max(dp(96), Math.min(dp(184),
                Math.min(Math.round(screenWidth * 0.47f), screenWidth - dp(152))));
        center.addView(title, new FrameLayout.LayoutParams(titleWidth, dp(54), Gravity.CENTER));
        header.addView(center, new LinearLayout.LayoutParams(0, dp(54), 1));

        header.addView(headerIcon(R.drawable.ic_settings, "Settings", onSettings),
                new LinearLayout.LayoutParams(dp(48), dp(48)));
        return header;
    }

    private ImageView headerIcon(int icon, String label, Runnable action) {
        ImageView view = new ImageView(getContext());
        view.setImageResource(icon);
        view.setColorFilter(TEXT);
        view.setPadding(dp(13), dp(13), dp(13), dp(13));
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setContentDescription(label);
        view.setFocusable(true);
        GradientDrawable circle = shape(0xCC101522, 0xFF49526C, 1, 24);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33B796FF), circle, null));
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private void sizeTrack(RecyclerView track, LinearLayoutManager layout, LevelAdapter adapter) {
        int height = track.getHeight();
        if (height <= 0) return;
        int top = Math.round(height * 0.045f);
        int bottom = Math.max(navigationInset + dp(10), Math.round(height * 0.17f));
        int rowHeight = Math.max(dp(70), (height - top - bottom) / 5);
        boolean firstLayout = adapter.rowHeight == 0;
        track.setPadding(0, top, 0, bottom);
        if (firstLayout || rowHeight != adapter.rowHeight) {
            adapter.rowHeight = rowHeight;
            adapter.notifyDataSetChanged();
        }
        if (firstLayout) {
            int selected = 0;
            for (int i = 0; i < levels.length; i++) {
                if (levels[i] == currentLevel) {
                    selected = i;
                    break;
                }
            }
            layout.scrollToPositionWithOffset(selected, 0);
        }
    }

    private void selectLevel(int level) {
        if (level > unlocked) {
            if (lastLockedLevel != level) {
                lastLockedLevel = level;
                lockedTaps = 0;
            }
            if (++lockedTaps < 5) return;
        }
        onLevelSelected.accept(level);
    }

    private final class LevelAdapter extends RecyclerView.Adapter<NodeHolder> {
        private int rowHeight;

        LevelAdapter() {
            setHasStableIds(true);
        }

        @Override
        public int getItemCount() {
            return levels.length;
        }

        @Override
        public long getItemId(int position) {
            return levels[position];
        }

        @Override
        public NodeHolder onCreateViewHolder(ViewGroup parent, int type) {
            return new NodeHolder(new LevelRow());
        }

        @Override
        public void onBindViewHolder(NodeHolder holder, int position) {
            holder.row.setLayoutParams(new RecyclerView.LayoutParams(-1, Math.max(dp(70), rowHeight)));
            holder.row.bind(position, levels[position]);
        }
    }

    private static final class NodeHolder extends RecyclerView.ViewHolder {
        private final LevelRow row;

        NodeHolder(LevelRow row) {
            super(row);
            this.row = row;
        }
    }

    private final class LevelRow extends ViewGroup {
        private final TextView label;
        private final ImageView node;
        private final ImageView halo;
        private int position;
        private int level;

        LevelRow() {
            super(LevelMapDialog.this.getContext());
            label = new TextView(getContext());
            label.setTextColor(TEXT);
            label.setTextSize(15);
            label.setTypeface(null, Typeface.BOLD);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                label.setAutoSizeTextTypeUniformWithConfiguration(8, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            }
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(label);
            halo = new ImageView(getContext());
            halo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(halo);
            node = new ImageView(getContext());
            node.setScaleType(ImageView.ScaleType.FIT_CENTER);
            node.setDuplicateParentStateEnabled(true);
            node.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(node);
            setFocusable(true);
            setOnClickListener(v -> selectLevel(level));
        }

        void bind(int position, int level) {
            this.position = position;
            this.level = level;
            boolean active = level == currentLevel;
            boolean locked = level > unlocked;
            label.setText("LEVEL " + level);
            label.setBackground(shape(active ? 0xF31E1530 : 0xF3111726,
                    active ? 0xFF724799 : 0xFF475268, 1, 24));
            GradientDrawable rim = shape(active ? 0xFF21133E : 0xFF151D2E,
                    active ? 0xFFE8C3FF : 0xFF9CA8BF, 2, 48);
            node.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33C498FF), rim, null));
            node.setImageResource(locked ? R.drawable.ic_level_lock : R.drawable.ic_level_play);
            node.setColorFilter(locked ? 0xFFBBC4D5 : TEXT);
            halo.setBackground(active ? shape(0x337B3BD5, 0x447D45D8, 3, 52) : null);
            setContentDescription("Level " + level + (active ? ", current" : "") + (locked ? ", locked" : ""));
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int height = MeasureSpec.getSize(heightSpec);
            int diameter = nodeDiameter(width, height);
            int iconInset = Math.max(dp(8), (diameter - dp(24)) / 2);
            node.setPadding(iconInset, iconInset, iconInset, iconInset);
            measureExactly(node, diameter, diameter);
            measureExactly(halo, diameter + dp(10), diameter + dp(10));
            int centerX = nodeCenter(position, width);
            int preferredWidth = Math.round(Math.min(width, dp(480)) * 0.34f);
            int labelWidth = Math.min(preferredWidth, Math.max(0, width - centerX - dp(12)));
            label.setPadding(diameter / 2 + dp(3), 0, dp(4), 0);
            measureExactly(label, labelWidth, dp(32));
            setMeasuredDimension(width, height);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int x = nodeCenter(position, right - left);
            int y = (bottom - top) / 2;
            int labelHalfHeight = label.getMeasuredHeight() / 2;
            label.layout(x, y - labelHalfHeight, x + label.getMeasuredWidth(), y - labelHalfHeight + label.getMeasuredHeight());
            centerChild(halo, x, y);
            centerChild(node, x, y);
        }
    }

    private final class TrackLine extends RecyclerView.ItemDecoration {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        TrackLine() {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setPathEffect(new DashPathEffect(new float[]{dp(6), dp(6)}, 0));
        }

        @Override
        public void onDraw(Canvas canvas, RecyclerView parent, RecyclerView.State state) {
            for (int i = 0; i < parent.getChildCount(); i++) {
                View row = parent.getChildAt(i);
                int position = parent.getChildAdapterPosition(row);
                if (position < 0 || position + 1 >= levels.length) continue;
                int width = row.getWidth();
                float x = row.getLeft() + nodeCenter(position, width);
                float endX = row.getLeft() + nodeCenter(position + 1, width);
                float fromY = (row.getTop() + row.getBottom()) * 0.5f;
                float height = row.getHeight();
                float bend = endX >= x ? dp(28) : -dp(28);
                path.rewind();
                path.moveTo(x, fromY);
                path.cubicTo(x - bend, fromY - height * 0.58f,
                        endX + bend, fromY - height * 0.42f, endX, fromY - height);
                paint.setColor(levels[position + 1] <= unlocked ? OPEN_TRACK : LOCKED_TRACK);
                canvas.drawPath(path, paint);
            }
        }
    }

    private int nodeCenter(int position, int width) {
        int mapWidth = Math.min(width, dp(480));
        return (width - mapWidth) / 2 + Math.round(mapWidth * NODE_POSITIONS[position % NODE_POSITIONS.length]);
    }

    private int nodeDiameter(int width, int rowHeight) {
        return Math.min(rowHeight - dp(10), Math.max(dp(46), Math.min(dp(68), Math.round(width * 0.17f))));
    }

    private static void measureExactly(View child, int width, int height) {
        child.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
    }

    private static void centerChild(View child, int centerX, int centerY) {
        int left = centerX - child.getMeasuredWidth() / 2;
        int top = centerY - child.getMeasuredHeight() / 2;
        child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
    }

    private GradientDrawable shape(int fill, int stroke, int weight, int corner) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setStroke(dp(weight), stroke);
        shape.setCornerRadius(dp(corner));
        return shape;
    }

    private int dp(float number) {
        return Math.round(number * getContext().getResources().getDisplayMetrics().density);
    }
}
