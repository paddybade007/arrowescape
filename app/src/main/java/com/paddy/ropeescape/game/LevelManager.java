package com.paddy.ropeescape.game;

import android.content.Context;

import com.google.gson.Gson;
import com.paddy.ropeescape.physics.FixedStepClock;
import com.paddy.ropeescape.physics.PhysicsEngine;
import com.paddy.ropeescape.physics.RopePhysics;
import com.paddy.ropeescape.physics.Vector3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class LevelManager {
    public static final int FINAL_LEVEL = 1000;
    private static final int[] COLORS = {
            0xFF00B96C, 0xFFF472B6, 0xFF3B82F6, 0xFFF59E0B, 0xFF06B6D4, 0xFFA855F7,
            0xFFF97316, 0xFFEA4D79, 0xFF94C92E, 0xFF4F46C9, 0xFFBA532B, 0xFF008679
    };
    private static final float CORD_RADIUS_RATIO = 0.24f;
    private static final float MAX_GRIP_STEP = CORD_RADIUS_RATIO * 0.65f;
    private static final float GRIP_HEIGHT = CORD_RADIUS_RATIO * 5.4f;

    public interface LevelListener {
        void onLevelLoaded(int levelNumber, int timerSeconds);
        void onFirstMoveStarted();
        void onMoveMade(int totalMoves);
        void onAnchorPickedUp();
        void onRopesReleased();
        void onTimerTick(int remainingSeconds);
        void onLevelCompleted(int levelNumber, int nextLevelNumber);
        void onLevelFailed();
    }

    private final PhysicsEngine physicsEngine = new PhysicsEngine();
    private final UntangleDetector untangleDetector = new UntangleDetector();

    private final List<BoardSlot> boardSlots = new ArrayList<>();
    private final Map<String, BoardSlot> slotMap = new HashMap<>();

    private final List<Anchor> anchors = new ArrayList<>();

    private final List<Rope> ropes = new ArrayList<>();
    private MoveSnapshot pendingMove;

    private final int[][] layouts;
    private int currentLevelNumber;

    private float slotRadius = 0.32f;
    private float boardHalfWidth;
    private float boardHalfDepth;

    private Anchor draggedAnchor;
    private final AnchorSettle anchorSettle = new AnchorSettle();
    private float liftHeight;
    private float liftProgress;
    private Anchor lastMovedAnchor;
    private BoardSlot highlightedSlot = null;
    private boolean isHighlightedSlotValid = false;

    private int moveCount = 0;
    private int timerSeconds = 0;
    private float timerAccumulator = 0f;
    private boolean timerEnabled = true;
    private boolean firstMoveStarted;
    private boolean isLevelFinished = false;

    private LevelListener listener;

    private final class MoveSnapshot {
        final List<Anchor> savedAnchors = new ArrayList<>(anchors);
        final List<BoardSlot> savedSlots = new ArrayList<>();
        final List<Rope.MoveState> savedRopes = new ArrayList<>();
        final int savedMoveCount = moveCount;
        final Anchor savedLastMovedAnchor = lastMovedAnchor;

        MoveSnapshot() {
            for (Anchor anchor : savedAnchors) savedSlots.add(anchor.currentSlot);
            for (Rope rope : ropes) savedRopes.add(rope.saveMoveState());
        }
    }

    public LevelManager(Context context) {
        try (InputStreamReader reader = new InputStreamReader(
                context.getAssets().open("levels.json"), StandardCharsets.UTF_8)) {
            layouts = new Gson().fromJson(reader, int[][].class);
            if (layouts.length != FINAL_LEVEL) throw new IllegalStateException("Incomplete campaign");
        } catch (IOException error) {
            throw new IllegalStateException("Could not read campaign", error);
        }
    }

    // Offline validation uses the same loading, movement and completion code as the app.
    LevelManager(int[][] layouts) {
        this.layouts = layouts;
    }

    public void setListener(LevelListener listener) {
        this.listener = listener;
    }

    public void setTimerEnabled(boolean enabled) {
        this.timerEnabled = enabled;
    }

    public int getTimerSeconds() {
        return timerSeconds;
    }

    public int timeBudgetSeconds(int level) {
        int count = (layouts[level - 1].length - 3) / 2;
        return 72 + 3 * Math.max(0, count - 5);
    }

    public int getDisplayedTimerSeconds() {
        return firstMoveStarted ? timerSeconds : 0;
    }

    static float slotRadiusForGrid(int rows, int columns) {
        return Math.min(0.38f, 3.2f / Math.max(rows, columns));
    }

    public void loadLevel(int levelNumber) {
        currentLevelNumber = levelNumber >= 1 && levelNumber <= layouts.length ? levelNumber : 1;
        int[] layout = layouts[currentLevelNumber - 1];
        physicsEngine.clear();
        boardSlots.clear();
        slotMap.clear();
        anchors.clear();
        ropes.clear();

        lastMovedAnchor = null;
        moveCount = 0;
        isLevelFinished = false;
        anchorSettle.clear();
        setDraggedAnchor(null);
        setHighlightedSlot(null, false);

        // A negative header stores the exact number of vacant slots. Each fixed start
        // is encoded as ~slotIndex, which also works for ropes beyond bit 31.
        int gridRows = layout[0];
        int gridCols = layout[1];
        int ropeCount = (layout.length - 3) / 2;
        boolean progressive = layout[2] < 0;
        int totalSlots = progressive ? 2 * ropeCount - layout[2] : gridRows * gridCols;
        timerSeconds = timeBudgetSeconds(currentLevelNumber);
        firstMoveStarted = false;
        timerAccumulator = 0f;

        slotRadius = slotRadiusForGrid(gridRows, gridCols);
        float gridSpacing = slotRadius * 2.5f;
        boardSlots.addAll(SlotLayout.create(currentLevelNumber, gridRows, gridCols, gridSpacing, totalSlots));
        boardHalfWidth = 0f;
        boardHalfDepth = 0f;
        for (BoardSlot slot : boardSlots) {
            slotMap.put(slot.key, slot);
            boardHalfWidth = Math.max(boardHalfWidth, Math.abs(slot.worldPos.x));
            boardHalfDepth = Math.max(boardHalfDepth, Math.abs(slot.worldPos.y));
        }

        for (int i = 0; i < ropeCount; i++) {
            int color = COLORS[(i + currentLevelNumber) % COLORS.length];
            int startIndex = layout[3 + i * 2];
            boolean fixed = progressive ? startIndex < 0 : (layout[2] & (1 << i)) != 0;
            Anchor start = addAnchor(startIndex < 0 ? ~startIndex : startIndex, fixed, color);
            Anchor end = addAnchor(layout[4 + i * 2], false, color);
            String id = "r" + i;
            float layer = Math.min(0.035f, slotRadius * 1.3f / ropeCount) * (ropeCount - i);
            // Bound mesh and solver costs for short spans while retaining detail on long cords.
            float span = start.worldPos.distance(end.worldPos) / gridSpacing;
            int particles = progressive ? Math.max(8, Math.min(24, 1 + (int) Math.ceil(span * 2.5f)))
                    : Math.max(24, Math.min(36, 1 + (int) Math.ceil(span * 5)));
            RopePhysics physics = new RopePhysics(id, start.id, end.id, color,
                    start.worldPos, end.worldPos, particles, layer);
            physics.ropeRadius = slotRadius * CORD_RADIUS_RATIO;
            physics.startPegRadius = start.pegRadius();
            physics.endPegRadius = end.pegRadius();
            physicsEngine.addRope(physics);
            ropes.add(new Rope(id, start, end, physics, color));
            physics.setEndpoints(start.worldPos, end.worldPos);
        }

        // Separate the initial layers before the first draw or pickup.
        physicsEngine.step(FixedStepClock.STEP_SECONDS);
        if (listener != null) {
            listener.onLevelLoaded(currentLevelNumber, timerSeconds);
        }
    }

    private Anchor addAnchor(int index, boolean fixed, int color) {
        Anchor anchor = new Anchor("a" + anchors.size(), fixed, fixed ? 0xFF9CA3AF : color);
        anchor.radius = slotRadius * 0.95f;
        anchor.setSlot(boardSlots.get(index));
        anchors.add(anchor);
        return anchor;
    }

    public float getBoardHalfWidth() {
        return boardHalfWidth;
    }

    public float getBoardHalfDepth() {
        return boardHalfDepth;
    }

    public boolean isLevelActive() {
        return hasLevel() && !isLevelFinished;
    }

    public void update(float dt) {
        if (!isLevelActive() || !(dt > 0f) || !Float.isFinite(dt)) return;
        updateAnchorSettle(dt);

        if (timerEnabled && firstMoveStarted && timerSeconds > 0 && physicsEngine.hasRopes()) {
            timerAccumulator += dt;
            if (timerAccumulator >= 1.0f) {
                timerAccumulator -= 1.0f;
                timerSeconds--;
                if (listener != null) {
                    listener.onTimerTick(timerSeconds);
                }
                if (timerSeconds <= 0) {
                    cancelDraggedAnchor();
                    isLevelFinished = true;
                    if (listener != null) {
                        listener.onLevelFailed();
                    }
                    return;
                }
            }
        }

        synchronizePhysics();
        physicsEngine.step(dt);

        for (int i = ropes.size() - 1; i >= 0; i--) {
            Rope rope = ropes.get(i);
            if (rope.isReleasing() && rope.advanceRelease(dt)) {
                ropes.remove(i);
                removeUnusedAnchor(rope.startAnchor);
                removeUnusedAnchor(rope.endAnchor);
            }
        }

        if (draggedAnchor == null && moveCount > 0 && physicsEngine.hasRopes()) {
            List<Rope> tangled = untangleDetector.findTangledRopes(ropes);
            boolean startedRelease = false;
            for (Rope rope : ropes) {
                if (!rope.isReleasing() && rope.observeCrossing(tangled.contains(rope))) {
                    rope.startRelease(lastMovedAnchor);
                    physicsEngine.removeRope(rope.physics);
                    startedRelease = true;
                }
            }
            if (startedRelease && listener != null) listener.onRopesReleased();
        }

        if (ropes.isEmpty()) {
            isLevelFinished = true;
            if (listener != null) {
                listener.onLevelCompleted(currentLevelNumber, nextLevelNumber());
            }
        }
    }

    private void synchronizePhysics() {
        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            if (!rope.isReleasing()) {
                rope.physics.setEndpoints(rope.startAnchor.worldPos, rope.endAnchor.worldPos);
            }
        }
    }

    /** Process the endpoint path in thickness-scaled increments before accepting a drop. */
    public void moveDraggedAnchor(float x, float y) {
        advanceDraggedAnchor(x, y, Integer.MAX_VALUE);
    }

    /** Returns whether the waypoint has been processed or the drag has ended. */
    public boolean advanceDraggedAnchor(float x, float y, int maxSteps) {
        Anchor anchor = draggedAnchor;
        if (anchor == null || anchorSettle.isRunning() || !Float.isFinite(x) || !Float.isFinite(y)) return true;
        boolean reached = advanceAnchorAlong(anchor, x, y, anchor.worldPos.z, maxSteps, true);
        // At 90/120 Hz a draw may arrive before the next fixed physics tick.
        physicsEngine.updateSplines();
        return reached;
    }

    private void liftWhenClear(Anchor anchor) {
        if (liftHeight == 0f && !untangleDetector.isAnchorCovered(anchor, ropes)) {
            liftHeight = slotRadius * GRIP_HEIGHT;
            physicsEngine.setLiftedAnchor(anchor.id);
        }
    }

    private boolean advanceAnchorAlong(Anchor anchor, float x, float y, float z, int maxSteps, boolean followFinger) {
        float limitX = getBoardHalfWidth() + slotRadius;
        float limitY = getBoardHalfDepth() + slotRadius;
        float startX = anchor.worldPos.x;
        float startY = anchor.worldPos.y;
        float startZ = anchor.worldPos.z;
        float dx = Math.max(-limitX, Math.min(limitX, x)) - startX;
        float dy = Math.max(-limitY, Math.min(limitY, y)) - startY;
        float dz = z - startZ;
        float increment = slotRadius * MAX_GRIP_STEP;
        int steps = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / increment);
        if (steps == 0) return true;
        float travel = (float) Math.sqrt(dx * dx + dy * dy) / steps;
        for (int step = 1; step <= Math.min(steps, maxSteps); step++) {
            float fraction = (float) step / steps;
            // A fast gesture may leave a cover and cross another cord in one input batch.
            float height = startZ + dz * fraction;
            if (followFinger) {
                liftWhenClear(anchor);
                height = Math.min(liftHeight, anchor.worldPos.z + travel);
            }
            anchor.worldPos.set(startX + dx * fraction, startY + dy * fraction, height);
            for (int i = 0; i < ropes.size(); i++) {
                Rope rope = ropes.get(i);
                if (!rope.isReleasing() && rope.hasAnchor(anchor)) {
                    rope.physics.setEndpoints(rope.startAnchor.worldPos, rope.endAnchor.worldPos);
                }
            }
            physicsEngine.resolveAnchorMotion(anchor.id);
        }
        return steps <= maxSteps;
    }

    public boolean canDropDraggedAnchor(BoardSlot slot) {
        return draggedAnchor != null && !anchorSettle.isRunning() && slot != null
                && slotMap.get(slot.key) == slot && (!slot.isOccupied || slot.currentAnchor == draggedAnchor);
    }

    public boolean dropDraggedAnchor(BoardSlot target) {
        Anchor anchor = draggedAnchor;
        if (anchor == null || anchorSettle.isRunning()) return false;
        if (canDropDraggedAnchor(target)) {
            moveDraggedAnchor(target.worldPos.x, target.worldPos.y);
            float dx = anchor.worldPos.x - target.worldPos.x;
            float dy = anchor.worldPos.y - target.worldPos.y;
            if (dx * dx + dy * dy <= 1e-6f && canDropDraggedAnchor(target)) {
                advanceAnchorAlong(anchor, target.worldPos.x, target.worldPos.y,
                        target.worldPos.z, Integer.MAX_VALUE, false);
                physicsEngine.updateSplines();
                commitDrop(anchor, target);
                return true;
            }
        }
        returnDraggedAnchor();
        return false;
    }

    public boolean animateDraggedAnchorDrop(BoardSlot target) {
        if (draggedAnchor == null || anchorSettle.isRunning()) return false;
        if (!canDropDraggedAnchor(target)) {
            returnDraggedAnchor();
            return false;
        }
        anchorSettle.start(draggedAnchor, target, true);
        return true;
    }

    public void returnDraggedAnchor() {
        if (draggedAnchor == null || anchorSettle.isRunning()) return;
        anchorSettle.start(draggedAnchor, draggedAnchor.currentSlot, false);
        setHighlightedSlot(null, false);
    }

    private void updateAnchorSettle(float dt) {
        if (!anchorSettle.isRunning()) {
            if (draggedAnchor != null) {
                liftWhenClear(draggedAnchor);
                if (liftHeight > 0f && liftProgress < 1f) {
                    liftProgress = Math.min(1f, liftProgress + dt / 0.09f);
                    float remaining = 1f - liftProgress;
                    Vector3 pin = draggedAnchor.worldPos;
                    float z = Math.max(pin.z, liftHeight * (1f - remaining * remaining));
                    advanceAnchorAlong(draggedAnchor, pin.x, pin.y, z, Integer.MAX_VALUE, false);
                }
            }
            return;
        }

        boolean done = anchorSettle.advance(dt);
        Vector3 position = anchorSettle.position;
        advanceAnchorAlong(draggedAnchor, position.x, position.y, position.z, Integer.MAX_VALUE, false);
        if (!done) return;

        BoardSlot target = anchorSettle.slot;
        boolean accepted = anchorSettle.accepted;
        anchorSettle.clear();
        if (accepted && canDropDraggedAnchor(target)) {
            commitDrop(draggedAnchor, target);
        } else {
            cancelDraggedAnchor();
        }
    }

    private void commitDrop(Anchor anchor, BoardSlot target) {
        BoardSlot origin = anchor.currentSlot;
        anchor.setSlot(target);
        if (target != origin) registerMoveMade(anchor);
        if (pendingMove != null) {
            cancelDraggedAnchor();
        } else {
            anchor.lifted = false;
            setDraggedAnchor(null);
            setHighlightedSlot(null, false);
        }
    }

    public void cancelDraggedAnchor() {
        MoveSnapshot snapshot = pendingMove;
        anchorSettle.clear();
        setDraggedAnchor(null);
        setHighlightedSlot(null, false);
        if (snapshot != null) restoreSnapshot(snapshot);
    }

    private void removeUnusedAnchor(Anchor anchor) {
        for (Rope rope : ropes) {
            if (rope.hasAnchor(anchor)) return;
        }
        anchor.setSlot(null);
        anchors.remove(anchor);
    }

    public Rope getAnchorRelease(Anchor anchor) {
        Rope release = null;
        for (Rope rope : ropes) {
            if (!rope.hasAnchor(anchor)) continue;
            if (!rope.isReleasing() || release != null) return null;
            release = rope;
        }
        return release;
    }

    public BoardSlot findNearestSlot(Vector3 worldPos, float maxDist) {
        BoardSlot best = null;
        float minDistSq = maxDist * maxDist;

        for (BoardSlot slot : boardSlots) {
            float dSq = slot.worldPos.distanceSquared(worldPos);
            if (dSq < minDistSq) {
                minDistSq = dSq;
                best = slot;
            }
        }
        return best;
    }

    private boolean hasActiveRope(Anchor anchor) {
        for (Rope rope : ropes) {
            if (!rope.isReleasing() && rope.hasAnchor(anchor)) return true;
        }
        return false;
    }

    public Anchor findHitAnchor(Vector3 boardPosition) {
        Anchor nearest = null;
        float bestDistance = Float.POSITIVE_INFINITY;
        for (Anchor anchor : anchors) {
            if (anchor.isFixed() || !hasActiveRope(anchor)) continue;
            float dx = anchor.worldPos.x - boardPosition.x;
            float dy = anchor.worldPos.y - boardPosition.y;
            float distance = dx * dx + dy * dy;
            float radius = anchor.radius * 2.3f;
            if (distance <= radius * radius && distance < bestDistance) {
                nearest = anchor;
                bestDistance = distance;
            }
        }
        return nearest;
    }

    public void setDraggedAnchor(Anchor anchor) {
        if (anchor != null && (anchor.isFixed() || draggedAnchor != null || !isLevelActive())) return;
        pendingMove = anchor == null ? null : new MoveSnapshot();
        this.draggedAnchor = anchor;
        boolean covered = anchor != null && untangleDetector.isAnchorCovered(anchor, ropes);
        physicsEngine.setLiftedAnchor(anchor != null && !covered ? anchor.id : null);
        if (anchor != null) {
            anchor.lifted = true;
            liftHeight = covered ? 0f : slotRadius * GRIP_HEIGHT;
            liftProgress = 0f;
            if (listener != null) listener.onAnchorPickedUp();
            for (Rope rope : ropes) {
                if (!rope.isReleasing()) rope.observeCrossing(true);
            }
        }
    }

    public Anchor getDraggedAnchor() {
        return draggedAnchor;
    }

    public void setHighlightedSlot(BoardSlot slot, boolean valid) {
        this.highlightedSlot = slot;
        this.isHighlightedSlotValid = valid;
    }

    public BoardSlot getHighlightedSlot() {
        return highlightedSlot;
    }

    public boolean isHighlightedSlotValid() {
        return isHighlightedSlotValid;
    }

    public void startFirstMove() {
        if (firstMoveStarted || draggedAnchor == null || !isLevelActive()) return;
        firstMoveStarted = true;
        if (listener != null) listener.onFirstMoveStarted();
    }

    public void registerMoveMade(Anchor anchor) {
        startFirstMove();
        pendingMove = null;
        lastMovedAnchor = anchor;
        moveCount++;
        if (listener != null) {
            listener.onMoveMade(moveCount);
        }
    }

    private void restoreSnapshot(MoveSnapshot snapshot) {
        for (Anchor anchor : anchors) anchor.setSlot(null);
        anchors.clear();
        for (int i = 0; i < snapshot.savedAnchors.size(); i++) {
            Anchor anchor = snapshot.savedAnchors.get(i);
            anchor.setSlot(snapshot.savedSlots.get(i));
            anchor.lifted = false;
            anchors.add(anchor);
        }

        physicsEngine.clear();
        ropes.clear();
        for (Rope.MoveState state : snapshot.savedRopes) {
            state.restore();
            Rope rope = state.rope;
            ropes.add(rope);
            if (!rope.isReleasing()) physicsEngine.addRope(rope.physics);
        }

        setHighlightedSlot(null, false);
        moveCount = snapshot.savedMoveCount;
        lastMovedAnchor = snapshot.savedLastMovedAnchor;
    }

    public int[] getLevelNumbers() {
        int[] numbers = new int[layouts.length];
        for (int i = 0; i < numbers.length; i++) numbers[i] = i + 1;
        return numbers;
    }

    private int nextLevelNumber() {
        return Math.min(layouts.length, currentLevelNumber + 1);
    }

    public void loadNextLevel() {
        if (hasLevel()) loadLevel(nextLevelNumber());
    }

    public void restartCurrentLevel() {
        loadLevel(currentLevelNumber);
    }

    public boolean hasLevel() {
        return currentLevelNumber > 0;
    }

    public int getCurrentLevelNumber() {
        return currentLevelNumber;
    }

    public List<BoardSlot> getBoardSlots() {
        return boardSlots;
    }

    public List<Anchor> getAnchors() {
        return anchors;
    }

    public List<Rope> getRopes() {
        return ropes;
    }

    public float getSlotRadius() {
        return slotRadius;
    }

    public int getMoveCount() {
        return moveCount;
    }
}