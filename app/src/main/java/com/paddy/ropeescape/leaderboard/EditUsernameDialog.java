package com.paddy.ropeescape.leaderboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import com.paddy.ropeescape.R;
import com.paddy.ropeescape.leaderboard.LeaderboardViewModel.NameAvailability;

import java.util.concurrent.Future;
import java.util.function.Consumer;

final class EditUsernameDialog {
    private static final long CHECK_DELAY_MS = 500;
    private static final int NEUTRAL = 0xFF4B5249;
    private static final int GREEN = 0xFF156B48;
    private static final int RED = 0xFF9E3333;

    private final EditText input;
    private final TextView status;
    private final View retry;
    private final AlertDialog dialog;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Check check;

    private Runnable pendingDebounce;
    private Future<?> pendingCheck;
    private long checkRevision;
    private String verifiedName;
    private boolean saving;

    interface Check {
        Future<?> submit(String name, Consumer<NameAvailability> completed);
    }

    interface Save {
        void submit(String name, Consumer<Integer> completed);
    }

    EditUsernameDialog(Activity activity, String current, Check check, Save save) {
        this.check = check;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, R.style.RankEditor);
        View content = LayoutInflater.from(builder.getContext()).inflate(R.layout.dialog_edit_username, null);
        input = content.findViewById(R.id.rank_username);
        status = content.findViewById(R.id.rank_name_status);
        retry = content.findViewById(R.id.rank_retry_check);
        input.setFilters(new InputFilter[0]);
        input.setText(current);
        input.selectAll();
        dialog = builder.setTitle(R.string.rank_edit)
                .setView(content)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.rank_save, null)
                .create();

        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> saveName(save));
            input.setOnEditorActionListener((view, action, event) -> {
                if (action != EditorInfo.IME_ACTION_DONE) return false;
                saveName(save);
                return true;
            });
            scheduleCheck(CHECK_DELAY_MS);
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                scheduleCheck(CHECK_DELAY_MS);
            }

            @Override public void afterTextChanged(Editable text) {}
        });
        retry.setOnClickListener(v -> scheduleCheck(0));
    }

    private void scheduleCheck(long delay) {
        if (!dialog.isShowing() || saving) return;
        cancelCheck();
        verifiedName = null;
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        String name = Username.normalize(draft());
        if (name.isEmpty()) {
            showStatus(R.string.rank_name_empty, NEUTRAL, false);
            return;
        }
        showStatus(R.string.rank_name_checking, NEUTRAL, false);
        long revision = checkRevision;
        pendingDebounce = () -> {
            pendingDebounce = null;
            pendingCheck = check.submit(name, result -> showAvailability(revision, name, result));
        };
        main.postDelayed(pendingDebounce, delay);
    }

    private void showAvailability(long revision, String name, NameAvailability result) {
        if (!dialog.isShowing() || revision != checkRevision || saving) return;
        pendingCheck = null;
        switch (result) {
            case AVAILABLE:
                verifiedName = name;
                showStatus(R.string.rank_name_available, GREEN, false);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                break;
            case TAKEN:
                showStatus(R.string.rank_name_taken, RED, false);
                break;
            case OFFLINE:
                showStatus(R.string.rank_name_offline, RED, true);
                break;
            case ERROR:
                showStatus(R.string.rank_name_check_error, RED, true);
                break;
        }
    }

    private void saveName(Save save) {
        String name = Username.normalize(draft());
        if (saving || !dialog.isShowing() || !name.equals(verifiedName)) return;
        saving = true;
        verifiedName = null;
        input.setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        showStatus(R.string.rank_name_saving, NEUTRAL, false);
        save.submit(name, result -> {
            if (!dialog.isShowing()) return;
            if (result == 0) {
                dialog.dismiss();
                return;
            }
            saving = false;
            input.setEnabled(true);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
            input.requestFocus();
            showStatus(result, RED, result != R.string.rank_name_taken);
        });
    }

    private void showStatus(int message, int color, boolean canRetry) {
        status.setText(message);
        status.setTextColor(color);
        retry.setVisibility(canRetry ? View.VISIBLE : View.GONE);
    }

    private void cancelCheck() {
        checkRevision++;
        if (pendingDebounce != null) {
            main.removeCallbacks(pendingDebounce);
            pendingDebounce = null;
        }
        if (pendingCheck != null) {
            pendingCheck.cancel(false);
            pendingCheck = null;
        }
    }

    AlertDialog show(Runnable dismissed) {
        dialog.setOnDismissListener(ignored -> {
            cancelCheck();
            dismissed.run();
        });
        input.requestFocus();
        Window window = dialog.getWindow();
        if (window != null) window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        return dialog;
    }

    String draft() {
        return input.getText().toString();
    }

    void dismiss() {
        dialog.dismiss();
    }
}
