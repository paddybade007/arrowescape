package com.paddy.arrowescape;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.Collections;
import java.util.function.Consumer;

final class LeaderboardScreen {
    private static final int NIGHT = 0xff100b30;
    private static final int WHITE = 0xfff8f6ff;
    private static final int GOLD = 0xffffcc45;
    private static final int PURPLE = 0xffa65aff;
    private static final int CYAN = 0xff55cfff;
    private static final int[] MEDAL_COLORS = {GOLD, 0xffccd9ff, 0xffffac70};
    private final MainActivity app;
    private final Runnable back;
    private final LeaderboardRepository repository;
    private FrameLayout root;
    private LinearLayout podium;
    private TextView countLabel;
    private TextView status;
    private TextView playerName;
    private TextView playerStats;
    private Button edit;
    private Button refreshButton;
    private RankingAdapter adapter;
    private LeaderboardResponse rankings;
    private final Consumer<LeaderboardRepository.State> rankingObserver = this::renderRankings;

    LeaderboardScreen(MainActivity app, Runnable back) {
        this.app = app;
        this.back = back;
        repository = LeaderboardRepository.get(app);
    }

    void showIn(Dialog dialog) {
        root = new FrameLayout(app);
        root.setBackgroundColor(NIGHT);
        ImageView backdrop = new ImageView(app);
        backdrop.setImageResource(R.drawable.leaderboard_backdrop);
        backdrop.setScaleType(ImageView.ScaleType.FIT_XY);
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = column();
        content.setPadding(dp(8), dp(4), dp(8), dp(12));
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        content.addView(header(), new LinearLayout.LayoutParams(-1, dp(82)));

        countLabel = label("♟  Loading players…", 16, WHITE, true);
        countLabel.setGravity(Gravity.CENTER);
        countLabel.setBackground(gradient(0xff211147, 0xff3b0c69, PURPLE, 30, 2));
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(-1, dp(42));
        countParams.setMargins(dp(48), dp(2), dp(48), 0);
        content.addView(countLabel, countParams);

        podium = row();
        podium.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams podiumParams = new LinearLayout.LayoutParams(-1, dp(128));
        content.addView(podium, podiumParams);

        LinearLayout board = column();
        board.setBackground(gradient(0xff252051, 0xff25104d, PURPLE, 23, 2));
        board.setPadding(dp(6), dp(5), dp(6), dp(6));
        LinearLayout headings = row();
        headings.setPadding(dp(18), dp(8), dp(16), dp(8));
        headings.addView(label("#", 15, WHITE, true), new LinearLayout.LayoutParams(dp(48), -2));
        headings.addView(label("Player", 15, WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        headings.addView(label("▰ Levels", 15, WHITE, true));
        board.addView(headings);

        status = label("", 13, WHITE, false);
        status.setPadding(dp(10), dp(5), dp(10), dp(5));
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        board.addView(status);

        RecyclerView list = new RecyclerView(app);
        list.setLayoutManager(new LinearLayoutManager(app));
        adapter = new RankingAdapter();
        list.setAdapter(adapter);
        board.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        content.addView(board, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout profile = row();
        profile.setPadding(dp(12), dp(8), dp(10), dp(8));
        profile.setBackground(gradient(0xff1e315f, 0xff1b1749, CYAN, 20, 2));
        profile.addView(avatar(dp(48), PURPLE), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout identity = column();
        identity.setPadding(dp(10), 0, dp(4), 0);
        playerName = label("", 18, WHITE, true);
        playerName.setSingleLine(true);
        playerName.setEllipsize(TextUtils.TruncateAt.END);
        playerStats = label("", 13, WHITE, false);
        identity.addView(playerName);
        identity.addView(playerStats);
        profile.addView(identity, new LinearLayout.LayoutParams(0, -2, 1));
        edit = action("✎ Edit", "Edit username", this::editName);
        edit.setTextColor(GOLD);
        edit.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                gradient(0xff202655, 0xff18143e, GOLD, 13, 2), null));
        profile.addView(edit, new LinearLayout.LayoutParams(dp(88), dp(46)));
        LinearLayout.LayoutParams profileParams = new LinearLayout.LayoutParams(-1, dp(72));
        profileParams.topMargin = dp(6);
        content.addView(profile, profileParams);

        dialog.setCanceledOnTouchOutside(true);
        dialog.setContentView(root);
        if (!dialog.isShowing()) dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            var config = app.getResources().getConfiguration();
            window.setLayout(dp(Math.min(430, config.screenWidthDp - 32)),
                    dp(Math.min(620, config.screenHeightDp - 80)));
        }
        bindProfile(repository.profile());
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) { repository.observe(rankingObserver); }
            @Override public void onViewDetachedFromWindow(View view) { repository.stopObserving(rankingObserver); }
        });
        repository.observe(rankingObserver);
    }

    private View header() {
        FrameLayout header = new FrameLayout(app);
        ImageView art = new ImageView(app);
        art.setImageResource(R.drawable.leaderboard_header);
        art.setScaleType(ImageView.ScaleType.FIT_XY);
        FrameLayout.LayoutParams artParams = new FrameLayout.LayoutParams(-1, -1);
        artParams.setMargins(dp(55), 0, dp(55), 0);
        header.addView(art, artParams);

        TextView title = label("Leaderboard", 25, GOLD, true);
        title.setGravity(Gravity.CENTER);
        title.setShadowLayer(dp(3), 0, dp(2), 0xff5c1909);
        FrameLayout.LayoutParams titleParams = new FrameLayout.LayoutParams(-1, dp(45), Gravity.BOTTOM);
        titleParams.setMargins(dp(70), 0, dp(70), dp(6));
        header.addView(title, titleParams);

        Button backButton = action("✕", "Close leaderboard", back);
        FrameLayout.LayoutParams backParams = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.START | Gravity.CENTER_VERTICAL);
        header.addView(backButton, backParams);
        refreshButton = action("⟳", "Refresh", this::refresh);
        FrameLayout.LayoutParams refreshParams = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.END | Gravity.CENTER_VERTICAL);
        header.addView(refreshButton, refreshParams);
        return header;
    }

    private void refresh() {
        repository.refresh();
    }

    private void renderRankings(LeaderboardRepository.State state) {
        rankings = state.rankings();
        status.setText(state.message());
        status.setVisibility(state.message().isEmpty() ? View.GONE : View.VISIBLE);
        int total = rankings == null ? 0 : rankings.totalPlayers();
        countLabel.setText(rankings == null ? "" : "♟  " + total + (total == 1
                ? " Registered Player" : " Registered Players"));
        bindProfile(repository.profile());
        bindPodium();
        adapter.notifyDataSetChanged();
        refreshButton.setEnabled(!state.loading());
    }

    private void editName() {
        EditUsernameDialog.show(app, repository, repository.profile().username(), () -> {
            if (root.isAttachedToWindow()) bindProfile(repository.profile());
        });
    }

    private void bindProfile(PlayerProfile profile) {
        playerName.setText(profile.username().isEmpty() ? "Player profile" : profile.username());
        LeaderboardPlayer own = rankings == null ? null : rankings.myRank();
        playerStats.setText((own == null ? "Unranked" : "Rank #" + own.rank())
                + "  ·  " + profile.levelsCompleted() + " Levels");
        edit.setEnabled(profile.registered());
    }

    private void bindPodium() {
        podium.removeAllViews();
        for (int rank : new int[]{2, 1, 3}) {
            LeaderboardPlayer player = null;
            if (rankings != null) {
                for (LeaderboardPlayer candidate : rankings.podium()) {
                    if (candidate.rank() == rank) player = candidate;
                }
            }
            LinearLayout.LayoutParams slot = new LinearLayout.LayoutParams(0, -1, 1);
            if (player == null) {
                podium.addView(new View(app), slot);
                continue;
            }
            LinearLayout column = column();
            column.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            column.setPadding(dp(2), 0, dp(2), rank == 1 ? dp(2) : dp(26));
            int medal = MEDAL_COLORS[rank - 1];
            TextView crown = label(rank == 1 ? "👑" : "✦", rank == 1 ? 31 : 23, medal, true);
            crown.setGravity(Gravity.CENTER);
            column.addView(crown);
            int avatarSize = dp(rank == 1 ? 72 : 56);
            column.addView(avatar(avatarSize, medal), new LinearLayout.LayoutParams(avatarSize, avatarSize));
            TextView badge = label(String.valueOf(rank), 19, WHITE, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(gradient(rank == 1 ? 0xffe22f22 : 0xff5c5686,
                    rank == 1 ? 0xff8c171e : 0xff35345e, medal, 10, 2));
            column.addView(badge, new LinearLayout.LayoutParams(dp(38), dp(34)));
            boolean current = rankings.myRank() != null && player.rank() == rankings.myRank().rank();
            TextView name = label(player.username() + (current ? " (You)" : ""), rank == 1 ? 17 : 13,
                    rank == 1 ? 0xff2b0b17 : WHITE, true);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(1);
            name.setEllipsize(TextUtils.TruncateAt.END);
            if (rank == 1) {
                name.setBackground(gradient(0xffffdf68, 0xffffa832, GOLD, 12, 1));
            }
            LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, dp(32));
            nameParams.topMargin = dp(2);
            column.addView(name, nameParams);
            TextView score = label(player.levelsCompleted() + " Levels", 14, WHITE, true);
            score.setGravity(Gravity.CENTER);
            column.addView(score);
            podium.addView(column, slot);
        }
    }

    private final class RankingAdapter extends RecyclerView.Adapter<RankingHolder> {
        private List<LeaderboardPlayer> rows() {
            return rankings == null ? Collections.emptyList() : rankings.remaining();
        }

        @Override public int getItemCount() { return rows().size(); }

        @NonNull @Override public RankingHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            LinearLayout container = column();
            container.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RankingHolder(container);
        }

        @Override public void onBindViewHolder(@NonNull RankingHolder holder, int position) {
            LinearLayout container = holder.container;
            container.removeAllViews();
            LeaderboardPlayer player = rows().get(position);
            LeaderboardPlayer own = rankings == null ? null : rankings.myRank();
            boolean current = own != null && player.rank() == own.rank();
            LinearLayout row = row();
            row.setMinimumHeight(dp(56));
            row.setPadding(dp(10), dp(5), dp(12), dp(5));
            row.setBackground(gradient(current ? 0xff314785 : 0xff2b245b,
                    current ? 0xff283668 : 0xff211847, current ? CYAN : PURPLE, 14, 1));
            int rank = player.rank();
            String medal = rank == 1 ? "👑" : rank == 2 ? "◆" : rank == 3 ? "⬟" : "#" + rank;
            row.addView(label(medal, 23, rank <= 3 ? MEDAL_COLORS[rank - 1] : WHITE, true),
                    new LinearLayout.LayoutParams(dp(50), -2));
            row.addView(avatar(dp(38), PURPLE), new LinearLayout.LayoutParams(dp(38), dp(38)));
            TextView name = label(player.username() + (current ? " (You)" : ""), 15, WHITE, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setPadding(dp(8), 0, 0, 0);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(label(String.valueOf(player.levelsCompleted()), 16, WHITE, true));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(5);
            container.addView(row, params);
        }
    }

    private static final class RankingHolder extends RecyclerView.ViewHolder {
        final LinearLayout container;
        RankingHolder(LinearLayout container) {
            super(container);
            this.container = container;
        }
    }

    private int dp(int value) { return app.dp(value); }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(app);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout column() {
        LinearLayout column = new LinearLayout(app);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView text = new TextView(app);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(null, Typeface.BOLD);
        return text;
    }

    private View avatar(int size, int stroke) {
        FrameLayout frame = new FrameLayout(app);
        frame.setBackground(gradient(0xff54129b, 0xff211046, stroke, 100, 2));
        ImageView icon = new ImageView(app);
        icon.setImageResource(R.drawable.ic_player_avatar);
        icon.setColorFilter(WHITE);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(size * 2 / 3,
                size * 2 / 3, Gravity.CENTER);
        frame.addView(icon, params);
        return frame;
    }

    private GradientDrawable gradient(int top, int bottom, int stroke, int radius, int width) {
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        background.setCornerRadius(dp(radius));
        background.setStroke(dp(width), stroke);
        return background;
    }

    private Button action(String title, String description, Runnable task) {
        Button button = app.button(title, task);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setTextSize(25);
        button.setTextColor(WHITE);
        button.setContentDescription(description);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                gradient(0xff1e1640, 0xff47105f, PURPLE, 15, 2), null));
        app.applyPressFeedback(button);
        return button;
    }
}
