# Rainbow Knots – Rope Escape

Open the project in Android Studio with Android SDK 36. The checked-in Gradle wrapper uses a Java 21 daemon. Drag a movable anchor to an empty slot and untangle the ropes before the timer expires.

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
