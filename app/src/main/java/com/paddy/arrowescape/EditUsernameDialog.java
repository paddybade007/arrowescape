package com.paddy.arrowescape;

import android.app.AlertDialog;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;

final class EditUsernameDialog {
    private EditUsernameDialog() {}

    static void show(MainActivity app, LeaderboardRepository repository, String username, Runnable saved) {
        EditText input = new EditText(app);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(username);
        input.setSelectAllOnFocus(true);
        FrameLayout field = new FrameLayout(app);
        field.setPadding(app.dp(20), 0, app.dp(20), 0);
        field.addView(input, new FrameLayout.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(app)
                .setTitle("Edit username").setView(field)
                .setNegativeButton("Cancel", null).setPositiveButton("Save", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            String name = input.getText().toString().trim();
            String error = PlayerRules.nameError(name);
            if (error != null) {
                input.setError(error);
                return;
            }
            view.setEnabled(false);
            repository.rename(name, renameError -> {
                if (renameError == null) {
                    if (dialog.isShowing()) dialog.dismiss();
                    saved.run();
                } else if (dialog.isShowing()) {
                    input.setError(renameError);
                    view.setEnabled(true);
                }
            });
        }));
        dialog.show();
    }
}
