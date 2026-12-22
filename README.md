# Rainbow Knots – Rope Escape

Open the project in Android Studio with Android SDK 36. The checked-in Gradle wrapper uses a Java 21 daemon. Drag a movable anchor to an empty slot and untangle the ropes before the timer expires.

## Playing the campaign

The board opens at 70% of its fitted size, centered below the HUD. Spread or pinch two fingers to zoom and slide both fingers together to pan. Lifting both fingers ends the camera gesture. Use one finger to move a peg. Restarting a level restores the overview.

The 1,000-level campaign starts with five ropes and two vacant sockets and ends with 50 ropes and 35 vacant sockets. Every tenth level is a Challenge. Every fiftieth is a Master. Each level has its own seed, and the six board shapes use the same slot coordinates during generation and play.

The offline generator starts with separated cords and moves endpoints into empty sockets. A later cord can occupy an earlier cord’s return socket. The generator scores that dependency chain, intersections, available one-move escapes, board size and solution length. Disjoint crossing pairs give a lower bound on required moves in the straight-cord model. The timed physics replay also checks for folds and snags before accepting a layout.

After an Android build, run `tools/campaign.ps1 generate` from PowerShell to regenerate the campaign and its retry seeds. Run `tools/campaign.ps1 verify` to reconstruct the shipped boards and replay their wins. Generation checkpoints are stored under `build/campaign`. These tools run on the development machine.

## Board themes

Open **Settings → Background** to choose Sky Blue, Natural White, Mint Green, Soft Lavender, or Warm Cream. Natural White is the default. Select **Random** to cycle through all five themes by level number.

## Leaderboard

Open **Settings → Leaderboard** to view the rankings or edit your profile. Tap a player in **Global** or **Weekly** to add them to your **Friends** board. The Friends list is saved on this device. A build without a leaderboard URL keeps the profile and progress on the device.

1. Create a private Google Sheet. Under **Extensions → Apps Script**, paste [Code.gs](backend/Code.gs), save, and run `setup` to authorize and create the rope-escape tab (or rename a valid existing Players tab without losing its rows).
2. Deploy the script as a **Web app** running as the owner with access set to **Anyone**. Keep the Sheet private. [Apps Script deployment instructions](https://developers.google.com/apps-script/guides/web)
3. Redeploy the updated Apps Script as a new web app version, then rebuild the app if the `/exec` URL changes.

Global and Friends rank by the highest completed level, then by the shortest elapsed clear time at that level. Weekly uses clears made since Monday at 00:00 UTC, including replays. Old scores use their existing completed-level count until the server receives newer data. Entries without a recorded time rank after timed entries at the same level. Exact ties use a stable player ID order.

The app queues progress and timing data while offline. The updated Apps Script adds the ranking columns to the existing Rope Escape sheet on the first timed sync. Update the existing web app deployment to enable Weekly, Friends, and timed ranks without changing the configured URL.

## Self-healing QA

Run the verification tasks from Android Studio or PowerShell.

| Task | What it checks |
| --- | --- |
| `.\gradlew.bat aiAnalyze` | Parses JSON and XML, inventories Java and Gradle sources, runs Android Lint, and resolves debug runtime dependencies. |
| `.\gradlew.bat aiTest` | Builds the app and test APK, executes JUnit, and runs instrumentation on authorized devices when available. |
| `.\gradlew.bat aiGameTest` | Validates all level layouts, searches for a route in the straight-rope model, and runs the test suite. |
| `.\gradlew.bat aiAutoFix` | Checks the project and attempts a bounded repair for failures tied to production Java when a provider is configured. |
| `.\gradlew.bat aiFullCheck` | Runs the same analysis, gameplay, test, and repair workflow as `aiAutoFix` and records the outcome. |
| `.\gradlew.bat aiReport` | Generates `.self-healing/report.md` with links to detailed JSON reports and their run artifacts. |
| `.\gradlew.bat aiRollback` | Restores the last accepted fix if the affected file still matches the recorded version. |

Reports and backups are kept in the ignored `.self-healing/` directory. Child Gradle builds run in an isolated copy to avoid sharing build locks with Android Studio. A finding can reference a source path in that copy. Failed checks return a nonzero exit code. Missing devices or zero executed tests are recorded separately, and incomplete coverage is marked inconclusive.

To enable a provider, set `AI_PROVIDER` to `ollama` (server on localhost port 11434) or `openai`, and set `AI_MODEL` to an installed or available model that supports structured JSON. With OpenAI, provide `OPENAI_API_KEY` through the environment and set `AI_OPENAI_ALLOW_SOURCE=true` to allow the selected source file and diagnostic context to be sent. Set `AI_VISION=true` to review fresh instrumentation screenshots with a vision-capable model. Vision observations are advisory.

Repairs are restricted to a single short replacement in an implicated production Java file. Suggested changes to gameplay, physics, input, the renderer, the main screen, or architecture are recorded for manual review. Each eligible diagnostic gets at most three attempts. The workflow saves and checksums the original before modifying it and restores candidates that fail verification. Only an eligible candidate that fixes the reported failure and preserves executed test coverage is retained.

The solver covers board geometry and reachable empty-slot moves. Its routes are model evidence. On connected devices, `aiGameTest` and `aiFullCheck` replay those routes through the real level manager and report each level as verified, unverified or unexecuted. A route can fail in the engine because of folds, collisions, timing or the search limits. Instrumentation also checks level loading, progression, first-level completion, undo, restart and UI startup. Device logs and Android window frame timings are captured when available. Physical touch replay, hinge-state automation and OpenGL FPS measurement are outside the current checks.
# rope-escape
