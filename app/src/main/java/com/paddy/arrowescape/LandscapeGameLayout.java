package com.paddy.arrowescape;

import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class LandscapeGameLayout {
    private static final int NAV_EDGE = 0xff4c88d9;
    private static final int TOOL_EDGE = 0xffa56cf7;
    private final MainActivity app;
    private final LinearLayout navigation;
    private final LinearLayout sidebar;
    private final LinearLayout toolRows;
    private final LinearLayout tools;

    LandscapeGameLayout(MainActivity app) {
        this.app = app;
        navigation = panel(NAV_EDGE);
        sidebar = column();

        LinearLayout goal = panel(TOOL_EDGE);
        heading(goal, "Goal");
        TextView instructions = text("Clear all arrows from the board", 12, PopupChrome.MUTED, false);
        goal.addView(instructions);
        sidebar.addView(goal, new LinearLayout.LayoutParams(-1, -2));

        tools = panel(TOOL_EDGE);
        heading(tools, "Tools");
        toolRows = new LinearLayout(app);
        toolRows.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(toolRows);
        LinearLayout.LayoutParams toolsParams = new LinearLayout.LayoutParams(-1, -2);
        toolsParams.topMargin = dp(8);
        sidebar.addView(tools, toolsParams);

        if (!app.reducedEffects && !app.highContrast) {
            View landscape = new View(app);
            landscape.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            landscape.setBackground(NeonGameChrome.horizon());
            LinearLayout.LayoutParams art = new LinearLayout.LayoutParams(-1, dp(73));
            art.topMargin = dp(8);
            sidebar.addView(landscape, art);
        }
    }

    void addNavigation(String label, int icon, int tint, boolean primary, Runnable action) {
        Button button = button(label, primary ? TOOL_EDGE : NAV_EDGE, primary ? 0xff5322a0 : 0xff172345, action);
        button.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        boolean compact = app.getResources().getConfiguration().screenHeightDp <= 420;
        int minHeight = dp(compact ? 37 : 48);
        button.setMinimumHeight(minHeight);
        button.setMinHeight(minHeight);
        button.setTextSize(compact ? 12 : 13);
        button.setPaddingRelative(dp(8), dp(3), dp(4), dp(3));
        button.setCompoundDrawablePadding(dp(6));
        button.setCompoundDrawablesRelative(icon(icon, tint, 20), null, null, null);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = navigation.getChildCount() == 0 ? 0 : dp(compact ? 3 : 5);
        navigation.addView(button, params);
    }

    void addTool(String name, int image, int tint, String cost, Runnable action) {
        Button button = button(name, tint, 0xff181d37, action);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(10);
        button.setPadding(dp(2), dp(5), dp(2), dp(5));
        button.setCompoundDrawables(null, icon(image, tint, 20), null, null);
        button.setCompoundDrawablePadding(dp(3));
        if (cost != null) {
            SpannableString styled = new SpannableString(name + "\n" + cost);
            styled.setSpan(new ForegroundColorSpan(PopupChrome.GOLD), name.length() + 1, styled.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            button.setText(styled);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        params.setMarginStart(toolRows.getChildCount() == 0 ? 0 : dp(4));
        toolRows.addView(button, params);
    }

    void addToolShortcut(String name, int image, int tint, Runnable action) {
        Button button = button(name, NAV_EDGE, 0xff172345, action);
        button.setTextSize(11);
        button.setPaddingRelative(dp(5), dp(4), dp(5), dp(4));
        button.setCompoundDrawablesRelative(icon(image, tint, 17), null, null, null);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(5);
        tools.addView(button, params);
    }

    void attach(LinearLayout root, LinearLayout header, View board, View progress) {
        root.addView(header, new LinearLayout.LayoutParams(-1, -2));
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));
        LinearLayout panes = new LinearLayout(app);
        panes.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams paneParams = new LinearLayout.LayoutParams(-1, 0, 1);
        paneParams.topMargin = dp(7);
        root.addView(panes, paneParams);

        int width = app.getResources().getConfiguration().screenWidthDp;
        int left = Math.min(188, Math.max(108, width * 19 / 100));
        int right = Math.min(225, Math.max(124, width * 22 / 100));
        panes.addView(scroll(navigation), new LinearLayout.LayoutParams(dp(left), -1));

        LinearLayout.LayoutParams boardParams = new LinearLayout.LayoutParams(0, -1, 1);
        boardParams.setMargins(dp(6), 0, dp(6), 0);
        panes.addView(board, boardParams);
        panes.addView(scroll(sidebar), new LinearLayout.LayoutParams(dp(right), -1));
    }

    static TextView brand(MainActivity app) {
        TextView view = new TextView(app);
        SpannableString title = new SpannableString("Arrow Escape");
        title.setSpan(new ForegroundColorSpan(0xffa981ff), 6, title.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        view.setText(title);
        view.setTextColor(PopupChrome.WHITE);
        view.setTypeface(null, Typeface.BOLD);
        view.setTextSize(18);
        view.setSingleLine();
        view.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        view.setPaddingRelative(app.dp(10), 0, app.dp(6), 0);
        Drawable icon = app.getDrawable(R.drawable.icon);
        if (icon != null) {
            icon.setBounds(0, 0, app.dp(30), app.dp(30));
            view.setCompoundDrawablesRelative(icon, null, null, null);
            view.setCompoundDrawablePadding(app.dp(7));
        }
        return view;
    }

    private Button button(String label, int edge, int fill, Runnable action) {
        Button button = app.button(label, action);
        button.setTextColor(PopupChrome.WHITE);
        button.setTypeface(null, Typeface.BOLD);
        button.setMinHeight(dp(48));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setIncludeFontPadding(false);
        button.setBackground(PopupChrome.action(app, 9, edge, fill));
        app.applyPressFeedback(button);
        return button;
    }

    private ScrollView scroll(View content) {
        ScrollView scroll = new ScrollView(app);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    private LinearLayout panel(int edge) {
        LinearLayout panel = column();
        panel.setPadding(dp(6), dp(6), dp(6), dp(6));
        panel.setBackground(PopupChrome.surface(app, 13, edge, 0xff1b1740));
        return panel;
    }

    private void heading(LinearLayout panel, String title) {
        TextView heading = text(title, 15, PopupChrome.WHITE, true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(4);
        panel.addView(heading, params);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(app);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(null, Typeface.BOLD);
        return text;
    }

    private Drawable icon(int resource, int tint, int size) {
        Drawable icon = app.getDrawable(resource);
        if (icon != null) {
            icon = icon.mutate();
            icon.setTint(tint);
            icon.setBounds(0, 0, dp(size), dp(size));
        }
        return icon;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(app);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private int dp(int value) { return app.dp(value); }
}
