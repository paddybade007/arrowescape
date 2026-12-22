package com.paddy.ropeescape.leaderboard;

import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.paddy.ropeescape.R;
import com.paddy.ropeescape.data.GamePreferences;

public final class LeaderboardActivity extends ComponentActivity {
    private static final String DRAFT = "username_draft";
    private static final String SELECTED_SCOPE = "rank_scope";
    private static final int[] TAB_IDS = {R.id.rank_global_tab, R.id.rank_weekly_tab, R.id.rank_friends_tab};
    private enum Scope { GLOBAL, WEEKLY, FRIENDS }

    private final LeaderboardAdapter adapter = new LeaderboardAdapter(this::editFriend);
    private Scope scope = Scope.GLOBAL;
    private RecyclerView list;
    private LeaderboardViewModel model;
    private EditUsernameDialog editor;
    private String restoredDraft;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setFinishOnTouchOutside(true);
        setContentView(R.layout.activity_leaderboard);
        findViewById(R.id.rank_screen).setClipToOutline(true);
        if (savedInstanceState != null) {
            restoredDraft = savedInstanceState.getString(DRAFT);
            int selected = savedInstanceState.getInt(SELECTED_SCOPE);
            if (selected >= 0 && selected < Scope.values().length) scope = Scope.values()[selected];
        }
        for (int i = 0; i < TAB_IDS.length; i++) {
            Scope tab = Scope.values()[i];
            findViewById(TAB_IDS[i]).setOnClickListener(view -> select(tab));
        }
        updateTabs();
        list = findViewById(R.id.rank_list);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        model = new ViewModelProvider(this).get(LeaderboardViewModel.class);
        findViewById(R.id.rank_back).setOnClickListener(view -> finish());
        findViewById(R.id.rank_refresh).setOnClickListener(view -> model.refresh());
        findViewById(R.id.rank_edit).setOnClickListener(view -> {
            LeaderboardViewModel.State current = model.state().getValue();
            if (current != null && current.profile != null) editName(current.profile.username);
        });
        model.state().observe(this, this::render);
        model.syncEvents().observe(this, model::onSynced);
    }

    @Override
    protected void onStart() {
        super.onStart();
        float density = getResources().getDisplayMetrics().density;
        android.content.res.Configuration configuration = getResources().getConfiguration();
        int width = Math.round(Math.min(510, configuration.screenWidthDp - 16) * density);
        int height = Math.round(Math.min(700, configuration.screenHeightDp - 20) * density);
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = width;
        params.height = height;
        params.gravity = Gravity.CENTER;
        params.dimAmount = 0.68f;
        window.setAttributes(params);
    }

    private void select(Scope next) {
        if (scope == next) return;
        scope = next;
        updateTabs();
        LeaderboardViewModel.State current = model.state().getValue();
        if (current != null) render(current);
        list.scrollToPosition(0);
        if (list.getVisibility() == View.VISIBLE) {
            list.animate().cancel();
            list.setAlpha(0.35f);
            list.animate().alpha(1f).setDuration(180).start();
        }
    }

    private void updateTabs() {
        for (int i = 0; i < TAB_IDS.length; i++) {
            TextView tab = label(TAB_IDS[i]);
            boolean active = i == scope.ordinal();
            tab.setSelected(active);
            tab.setTextColor(active ? Color.WHITE : 0xFF345548);
        }
    }

    private LeaderboardResponse selectedBoard(LeaderboardViewModel.State state) {
        LeaderboardResponse rankings = state.rankings;
        if (rankings == null) return null;
        if (scope == Scope.WEEKLY) {
            return state.status == LeaderboardViewModel.Status.READY
                    || rankings.weekStart == GamePreferences.weekStart(System.currentTimeMillis())
                    ? rankings.weekly : null;
        }
        if (scope == Scope.FRIENDS) {
            return rankings.friendsKey.equals(android.text.TextUtils.join(",", state.friends)) ? rankings.friends : null;
        }
        return rankings;
    }

    void render(LeaderboardViewModel.State state) {
        boolean loading = state.status == LeaderboardViewModel.Status.LOADING;
        show(R.id.rank_refresh, !loading);
        show(R.id.rank_loading, loading);
        LeaderboardResponse board = selectedBoard(state);
        boolean populated = board != null && board.totalPlayers > 0;
        show(R.id.rank_list, populated);
        show(R.id.rank_placeholder, !populated);
        show(R.id.rank_total, board != null || scope == Scope.WEEKLY);
        if (scope == Scope.WEEKLY) {
            label(R.id.rank_total).setText(R.string.rank_week_info);
        } else if (board != null) {
            label(R.id.rank_total).setText(getResources().getQuantityString(
                    R.plurals.rank_competitor_count, board.totalPlayers, board.totalPlayers));
        }
        adapter.submit(board, state.friends);
        renderStatus(state, board, populated);
        PlayerProfile local = state.profile;
        show(R.id.rank_profile, local != null);
        if (local == null) return;
        String detected = local.detectedUsername(state.rankings);
        String displayedName = detected == null ? local.username : detected;
        label(R.id.rank_my_name).setText(displayedName);
        findViewById(R.id.rank_edit).setEnabled(detected == null);
        String rank = board == null || board.myRank == null ? getString(R.string.rank_unknown)
                : getString(R.string.rank_number, board.myRank.rank);
        LeaderboardPlayer serverScore = board == null ? null : board.myRank;
        String score;
        if (serverScore != null) {
            score = getString(R.string.rank_level_value, serverScore.bestLevel);
            if (serverScore.bestTimeMs > 0) score += " · " + LeaderboardAdapter.formatTime(serverScore.bestTimeMs);
        } else if (local.ranking != null && scope == Scope.WEEKLY && local.ranking.weeklyLevel > 0) {
            score = getString(R.string.rank_level_value, local.ranking.weeklyLevel);
        } else if (scope == Scope.WEEKLY) {
            score = getString(R.string.rank_unknown);
        } else {
            score = getString(R.string.rank_level_value,
                    local.ranking == null ? local.levelsCompleted : local.ranking.bestLevel);
        }
        label(R.id.rank_my_stats).setText(getString(R.string.rank_profile, rank, score));
        LeaderboardAdapter.bindAvatar(label(R.id.rank_my_avatar), displayedName,
                serverScore == null ? displayedName : serverScore.avatarSeed());
        label(R.id.rank_pending).setText(detected == null ? R.string.rank_sync_pending
                : R.string.rank_detected_username);
        show(R.id.rank_pending, local.needsSync() && state.status != LeaderboardViewModel.Status.UNCONFIGURED);
        if (restoredDraft != null) {
            if (detected == null) editName(restoredDraft);
            restoredDraft = null;
        }
    }

    private void renderStatus(LeaderboardViewModel.State state, LeaderboardResponse board, boolean populated) {
        int title = R.string.rank_empty;
        int detail = R.string.rank_empty_detail;
        int banner = 0;
        switch (state.status) {
            case LOADING:
                title = R.string.rank_loading;
                detail = 0;
                break;
            case UNCONFIGURED:
                title = R.string.rank_unconfigured;
                detail = R.string.rank_local_detail;
                break;
            case OFFLINE:
                title = R.string.rank_offline;
                detail = R.string.rank_offline_detail;
                if (populated) banner = R.string.rank_offline_cache;
                break;
            case ERROR:
                title = R.string.rank_error;
                detail = R.string.rank_error_detail;
                if (populated) banner = R.string.rank_error_cache;
                break;
            case PROFILE_ERROR:
                title = R.string.rank_profile_error;
                detail = R.string.rank_profile_detail;
                if (populated) banner = R.string.rank_profile_error;
                break;
            case SAVE_ERROR:
                title = R.string.rank_save_error;
                detail = 0;
                if (populated) banner = R.string.rank_save_error;
                break;
            case READY:
                if (scope == Scope.FRIENDS && state.friends.isEmpty()) {
                    title = R.string.rank_friends_empty;
                    detail = R.string.rank_friends_empty_detail;
                } else if (board == null && scope != Scope.GLOBAL) {
                    title = R.string.rank_scope_unavailable;
                    detail = R.string.rank_scope_unavailable_detail;
                } else if (scope == Scope.WEEKLY) {
                    title = R.string.rank_week_empty;
                    detail = R.string.rank_week_empty_detail;
                } else if (scope == Scope.FRIENDS) {
                    title = R.string.rank_friends_empty;
                    detail = R.string.rank_friends_empty_detail;
                }
                break;
        }
        show(R.id.rank_banner, banner != 0);
        if (banner != 0) label(R.id.rank_banner).setText(banner);
        label(R.id.rank_message).setText(title);
        show(R.id.rank_detail, detail != 0);
        if (detail != 0) label(R.id.rank_detail).setText(detail);
    }

    private void editFriend(LeaderboardPlayer player) {
        LeaderboardViewModel.State state = model.state().getValue();
        if (state == null || isFinishing()) return;
        boolean add = !state.friends.contains(player.playerId);
        int action = add ? R.string.rank_friend_add : R.string.rank_friend_remove;
        new AlertDialog.Builder(this)
                .setTitle(action)
                .setMessage(getString(add ? R.string.rank_friend_question_add
                        : R.string.rank_friend_question_remove, player.username))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(action, (dialog, button) ->
                        model.changeFriend(player.playerId, add, saved -> {
                            if (!saved && !isFinishing()) {
                                Toast.makeText(this, R.string.rank_friend_limit, Toast.LENGTH_SHORT).show();
                            }
                        }))
                .show();
    }

    private void editName(String name) {
        if (editor != null) return;
        editor = new EditUsernameDialog(this, name, model::checkUsername, model::rename);
        editor.show(() -> editor = null);
    }

    private TextView label(int id) {
        return findViewById(id);
    }

    private void show(int id, boolean visible) {
        findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putInt(SELECTED_SCOPE, scope.ordinal());
        if (editor != null) state.putString(DRAFT, editor.draft());
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (editor != null) editor.dismiss();
        super.onDestroy();
    }
}
