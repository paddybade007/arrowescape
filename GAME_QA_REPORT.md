# RopeEscape gameplay and QA report

## Reference and scope

The supplied gameplay collage shows a short, flexible rope bending as its anchor is dragged around a crossing, then retracting as it becomes clear. The workspace did not contain `reference/gameplay.mp4` or `reference/gameplay_frames.jpg`, so the supplied collage was the visual reference. Its final completion scene was excluded. The existing RopeEscape completion flow, original assets, package ID `com.paddy.ropeescape`, SDK configuration, preference keys, and all 500 level definitions were preserved.

## Root causes and fixes

| Root cause | Change |
| --- | --- |
| One crossing-order entry represented an entire rope pair. Two crossings between the same ropes could therefore be forced to use the same vertical order. | Track crossings by position along both ropes with a short expiration window. Thickness-aware capsule contacts also handle nonadjacent segments of the same rope. |
| Drag updates moved anchors before the collision solver ran. Pointer index zero could also change meaning during multitouch. | Track the initiating pointer ID and sample anchor travel in increments sized relative to rope thickness. Each increment checks reach and resolves contact. The anchor retains its grab offset. |
| Invalid drops changed the in-progress rope geometry before snapping back. | Animate the anchor back, then restore the pre-gesture rope and slot snapshot. Cancellation and pause restore the snapshot immediately. |
| A wrap pinned the entire rope, and a separate rendering pass moved the cover spline after physics. Untangle detection read that rendered path. | Guide the wrapped span in particle state and leave the tails free to flex and collide. Detect tangles from physical segment crossings and active wraps. Render from the same particles with one bounded midpoint between neighbors. |
| Simulation had a variable display-derived delta. Per-rope rendering also rebuilt the identity MVP and allocated mesh basis vectors every frame. | Use a fixed 60 Hz simulation with bounded catch-up. Reuse mesh basis vectors and the view-projection matrix, and update the camera projection when viewport or level changes. |

Additional fixes in the physical-device validation pass:

| Root cause | Change |
| --- | --- |
| A projected crossing could satisfy its vertical gap while the true closest points of steep capsules still intersected. Very short and collapsed segments also confused the closest-point calculation. | Solve the three-dimensional clearance as well as the over-under order and handle degenerate segments explicitly. |
| The pair cache could merge two nearby crossings during one solver pass. An engaged wrap also let a player lift the anchor when there was no room for another wrap lane. | Match distinct contacts separately within each pass. Use existing fold engagement to decide whether the anchor can lift, independent of room for another wrap. |
| A batched Android touch event could lose intermediate bends in the user's path. | Forward historical samples for the active pointer in order before processing the latest position. |
| Completion recomputed rewards instead of using the loaded level's award. Coins and level progress were persisted separately, and repeated dialog actions could queue redundant transitions. | Use the configured award, persist it with unlock progress in one update, and make the result actions single-use. Level 1 awards the authored 30 coins. |
| A dense board submitted 26 separate slot draws. Crossing-light calculations repeatedly recomputed projected segment bounds. | Render the 26 slots in one OpenGL ES 3.0 instanced draw and reuse each projected segment's bounds within a frame. Release shader objects after the link attempt. |

The contact solver builds on the existing position-based constraints. Pointer ownership follows Android's pointer-ID semantics. [Position Based Dynamics](https://doi.org/10.2312/PE/vriphys/vriphys06/071-080) · [Android MotionEvent reference](https://developer.android.com/reference/android/view/MotionEvent)

## Build and level validation

| Check | Result |
| --- | --- |
| Debug APK | Built successfully. [app-debug.apk](app/build/outputs/apk/debug/app-debug.apk) |
| Android Lint | Earlier source validation passed. Latest rerun timed out in the local Gradle tool call after a prior daemon Metaspace error; no new Lint result was produced. |
| JVM tests | Eight passed after the contact and degenerate-segment regressions were added. Includes crossing order, fixed-step cadence, folded geometry, collision clearances, vector degeneracy, and host timing. |
| Model validation | 500/500 layouts pass structural and straight-rope route generation. This is only model evidence; it does not establish playability in the physics engine. [Per-level routes](.self-healing/runs/718655a8-01c8-446c-a4b5-c427a066ed1b/report.json) |
| On-device level loading | 500/500 levels loaded on OPPO RMX2001 (Android 11, 1080x2400) with unique occupied slots, valid rope endpoints, and finite particle positions. Runtime: 15.6 s. |
| Engine replay | First 10 model witness routes: **3 verified, 7 unverified** (levels 3, 5-10). Causes include rejected drops, occupied destinations, fixed anchors in generated routes, and ropes remaining after a nominal solution. This disproves the earlier claim that all 500 were gameplay-verified. [Replay artifact](GAME_QA_replay_tmp.json) |
| Device move tests | First-level completion/release, undo/restart, occupied-slot rollback, and untangle detector: 4 tests passed. |
| Device UI/touch test | Failed in the app-window visibility assertion. Follow-up device inspection showed the notification/lock screen covering the app and black captured frames (battery at 11%); this is an environmental interruption, not evidence of a rendering defect. Touch cancellation was therefore not reached by this test. It remains unverified. |
| `aiGameTest` task | Did not complete instrumentation: offline Gradle cache lacks `com.android.tools.utp:gradle-work-action:32.5.3`. Manual ADB instrumentation was used instead. |
| Debug APK and Android test APK | Built successfully. Installed with `adb install -r` to preserve app data. |
| Android Lint | Previous successful report remains available at [Lint report](app/build/reports/lint-results-debug.html); the current detailed-log change did not finish a new Lint run because the local Gradle task timed out. |

Reproduced on Windows with the existing wrapper.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug aiGameTest aiReport --offline --continue --console=plain
```

## Step-by-step logs

`aiAnalyze`, `aiTest`, `aiGameTest`, `aiAutoFix`, `aiFullCheck`, and `aiRollback` now emit timestamped workflow events to the Gradle console and a durable per-run `workflow.log` beside `report.json`. Command logs still capture each Gradle/ADB process output separately. The fix workflow logs baselines, candidate files, each of up to three attempts, validation outcome, backup, accepted patch or automatic rollback; credentials are not included.

The Android replay harness writes `qa-level-replay.log` beside the atomic JSON replay artifact. It records run range, every level load and result, each move decision, drag/drop, settle frames, wrapping/release counters, checkpoints, and finish status. Its JSON `finished` value is true only when every level in the requested range was attempted and verified. These files are stored under the app's external `rope-qa` directory during manual instrumentation; the previous first-10 replay was performed before this detailed log build.

## Performance measurement

The Windows JVM fixture used eight ropes with 36 particles each, 60 warm-up steps, and 120 measured steps. The latest direct Gradle measurement was **4.28 ms median** and **4.73 ms p95** per fixed host step. This is not a device frame-time measurement. [JUnit measurement](app/build/test-results/testDebugUnitTest/TEST-com.paddy.ropeescape.physics.RopePhysicsTest.xml)

The OPPO device was available for instrumentation but UI frame timing was not captured in this pass. 60 FPS, GPU time, memory behavior under prolonged play, foldable/window resizing, and crash-free long sessions remain unmeasured.

## Remaining acceptance gaps

- Only levels 1-10 have had solver routes replayed through the engine; only 1, 2, and 4 verified. Generated witnesses for 3 and 5-10 fail, so solvability of those levels and the remaining 490 levels is unresolved. The route generator ignores enough physics/game rules to yield invalid moves.
- The UI launch/touch cancellation instrumentation test failed on this device because the restart control was not shown during assertion. The foreground window was Telegram/notification shade immediately after the run; rerun with the game foregrounded and investigate if reproducible.
- Thickness-scaled path samples reduce skipped contacts, but do not prove continuous collision detection for every segment pair.
- No sustained frame pacing or memory profile was recorded. Reference timing, arbitrary wrapping and unwrapping, lifecycle interruptions, and 60 FPS still need device QA.

## Files changed in this upgrade

| Area | Files |
| --- | --- |
| Android lifecycle and input | `MainActivity.java`, `input/TouchController.java` |
| Gameplay and topology | `game/LevelManager.java`, `game/Rope.java`, `game/RopeFold.java`, `game/UntangleDetector.java` |
| Physics | `physics/PhysicsEngine.java`, `physics/RopePhysics.java`, `physics/Vector3.java`, `physics/FixedStepClock.java` |
| Rendering | `gfx/GameRenderer.java`, `gfx/RopeMeshGenerator.java`, `gfx/BoardRenderer.java`, `gfx/RopeCrossingLighting.java`, `gfx/ShaderUtils.java` |
| Progress persistence | `data/GamePreferences.java` |
| Tests | `GameplayTest.java`, `RopePhysicsTest.java`, `UntangleDetectorTest.java`, `GamePreferencesTest.java` |
| QA workflow logs | `buildSrc/src/main/groovy/qa/QaWorkflow.groovy`, `buildSrc/src/main/groovy/qa/RepairWorkflow.groovy` |
| Replay logs | `app/src/androidTest/java/com/paddy/ropeescape/game/GameplayTest.java` |
| Report | `GAME_QA_REPORT.md` |
