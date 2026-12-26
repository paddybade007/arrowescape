# Rope Escape leaderboard

The Android app sends JSON POST requests to the configured /exec deployment with
sheetName set to rope-escape. The leaderboard action is read-only. Its public rows
contain rank, username and levelsCompleted. It returns the requesting device's
public row separately, even outside the top 100.

## Production migration

Before updating the existing deployment, confirm that its spreadsheet schema
matches Code.gs. This copy expects a rope-escape tab in the private spreadsheet
named by the SPREADSHEET_ID script property. It expects Player ID, Token hash,
Username, Levels completed, and optionally deviceHash in columns A through E.

For an installation of this repository's earlier script that still uses the
LeaderboardPlayers tab, back up and rename that tab to rope-escape if there is
no existing rope-escape tab. If both tabs exist, reconcile their records before
deploying. Preserve the internal player IDs, token hashes, usernames, scores, and
existing device hashes. The handler reports sheetUnavailable rather than
creating a competing tab. Edit the current web app deployment to use the new
version so its /exec URL stays the same.

## Recovery

Registration checks the device binding under a script lock. A legacy UUID
can claim its existing row only with the original token and an unclaimed
device. Existing device hashes continue to resolve. Repeat registration with
the original token restores the server profile without resetting its score.

Android stores the token with Keystore encryption. The existing backup agent
can restore the original credential when Android restores a backup from a
transport with client-side encryption. With no original credential, Android
can restore the public username, score and rank for the same Android ID.
Account writes remain locked. The current API has no independent recovery
credential that can prove ownership and replace a lost token.

Run the isolated contract tests with
`node --test leaderboard-backend/Code.test.cjs`.
