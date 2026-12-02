package com.paddy.ropeescape.game;

import android.content.Context;
import android.graphics.Color;
import android.util.Log;

import com.paddy.ropeescape.physics.PhysicsEngine;
import com.paddy.ropeescape.physics.RopePhysics;
import com.paddy.ropeescape.physics.Vector3;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class LevelManager {
    public static final int FINAL_LEVEL = 500;
    private static final String TAG = "LevelManager";
    private static final int MAX_UNDO_MOVES = 30;

    public interface LevelListener {
        void onLevelLoaded(int levelNumber, int timerSeconds, int coins);
        void onMoveMade(int totalMoves);
        void onAnchorPickedUp();
        void onRopeWrapped();
        void onRopesReleased();
        void onMoveUndone(int totalMoves);
        void onTimerTick(int remainingSeconds);
        void onLevelCompleted(int levelNumber, int nextLevelNumber, int earnedCoins);
        void onLevelFailed();
    }

    private final Context context;
    private final PhysicsEngine physicsEngine = new PhysicsEngine();
    private final UntangleDetector untangleDetector = new UntangleDetector();

    private final List<BoardSlot> boardSlots = new ArrayList<>();
    private final Map<String, BoardSlot> slotMap = new HashMap<>();

    private final List<Anchor> anchors = new ArrayList<>();
    private final Map<String, Anchor> anchorMap = new HashMap<>();

    private final List<Rope> ropes = new ArrayList<>();
    private final Deque<MoveSnapshot> moveHistory = new ArrayDeque<>();
    private MoveSnapshot pendingMove;
    private final List<RopeFold> visibleFolds = new ArrayList<>();
    private final List<RopePhysics.FoldGuide> foldGuides = new ArrayList<>();
    private final List<RopeFold> engagedFolds = new ArrayList<>();

    private JSONArray levelsArray;
    private int currentLevelIndex = 0;
    private int currentLevelNumber = 1;

    private int gridRows = 4;
    private int gridCols = 4;
    private float slotRadius = 0.32f;
    private float gridSpacing = 0.95f;

    private Anchor draggedAnchor = null;
    private Anchor lastMovedAnchor;
    private BoardSlot highlightedSlot = null;
    private boolean isHighlightedSlotValid = false;

    private int moveCount = 0;
    private int timerSeconds = 0;
    private float timerAccumulator = 0f;
    private boolean isTimerRunning = false;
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
        this.context = context;
        loadLevelsJson();
    }

    public void setListener(LevelListener listener) {
        this.listener = listener;
    }

    private void loadLevelsJson() {
        try {
            levelsArray = new JSONArray(readLevelAsset("levels.json"));
            JSONArray layouts = new JSONArray(readLevelAsset("generated_levels.json"));
            int authoredLevels = levelsArray.length();
            for (int i = 0; i < layouts.length(); i++) {
                levelsArray.put(createGeneratedLevel(authoredLevels + i + 1, layouts.getJSONArray(i)));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error reading level data", e);
        }
    }

    private String readLevelAsset(String name) throws IOException {
        try (InputStream stream = context.getAssets().open(name);
             ByteArrayOutputStream contents = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) contents.write(buffer, 0, count);
            return new String(contents.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static JSONObject createGeneratedLevel(int number, JSONArray layout) throws JSONException {
        String[] colors = {"#00B96C", "#F472B6", "#3B82F6", "#F59E0B",
                "#06B6D4", "#A855F7", "#F97316", "#EA4D79"};
        int columns = layout.getInt(1);
        int fixedSlots = layout.getInt(2);
        JSONArray movable = new JSONArray();
        JSONArray fixed = new JSONArray();
        JSONArray ropes = new JSONArray();
        for (int i = 3; i < layout.length(); i += 2) {
            int ropeIndex = (i - 3) / 2;
            String color = colors[(ropeIndex + number) % colors.length];
            for (int end = 0; end < 2; end++) {
                int slot = layout.getInt(i + end);
                JSONObject anchor = new JSONObject()
                        .put("id", "a" + (i + end))
                        .put("row", slot / columns)
                        .put("col", slot % columns);
                if ((fixedSlots & (1 << (i + end - 3))) != 0) {
                    fixed.put(anchor);
                } else {
                    movable.put(anchor.put("color", color));
                }
            }
            ropes.put(new JSONObject()
                    .put("id", "r" + ropeIndex)
                    .put("startAnchorId", "a" + i)
                    .put("endAnchorId", "a" + (i + 1))
                    .put("color", color)
                    .put("initialZOffset", 0.28 - ropeIndex * 0.035));
        }

        return new JSONObject()
                .put("levelNumber", number)
                .put("gridRows", layout.getInt(0))
                .put("gridCols", columns)
                .put("hiddenSlots", new JSONArray().put("0,0").put("0,4").put("5,0").put("5,4"))
                .put("timerSeconds", 60)
                .put("rewardCoins", 50 + number * 10)
                .put("fixedAnchors", fixed)
                .put("movableAnchors", movable)
                .put("ropes", ropes);
    }

    public void loadLevel(int levelNumber) {
        if (levelsArray == null || levelsArray.length() == 0) return;

        JSONObject levelJson = null;
        for (int i = 0; i < levelsArray.length(); i++) {
            JSONObject l = levelsArray.optJSONObject(i);
            if (l != null && l.optInt("levelNumber") == levelNumber) {
                levelJson = l;
                currentLevelIndex = i;
                break;
            }
        }

        if (levelJson == null) {
            // Fallback to first level
            levelJson = levelsArray.optJSONObject(0);
            currentLevelIndex = 0;
        }

        buildLevelFromJsonObject(levelJson);
    }

    private void buildLevelFromJsonObject(JSONObject json) {
        physicsEngine.clear();
        boardSlots.clear();
        slotMap.clear();
        anchors.clear();
        anchorMap.clear();
        ropes.clear();
        moveHistory.clear();

        lastMovedAnchor = null;
        moveCount = 0;
        isLevelFinished = false;
        setDraggedAnchor(null);
        setHighlightedSlot(null, false);

        currentLevelNumber = json.optInt("levelNumber", 1);
        gridRows = json.optInt("gridRows", 4);
        gridCols = json.optInt("gridCols", 4);
        timerSeconds = json.optInt("timerSeconds", 0);
        int rewardCoins = json.optInt("rewardCoins", 50);

        isTimerRunning = (timerSeconds > 0);
        timerAccumulator = 0f;

        // Dynamic slot scaling & centering
        slotRadius = Math.min(0.38f, 3.2f / Math.max(gridRows, gridCols));
        gridSpacing = slotRadius * 2.5f;

        Set<String> hiddenSlots = new HashSet<>();
        JSONArray hiddenArr = json.optJSONArray("hiddenSlots");
        if (hiddenArr != null) {
            for (int i = 0; i < hiddenArr.length(); i++) {
                hiddenSlots.add(hiddenArr.optString(i));
            }
        }

        float boardWidth = (gridCols - 1) * gridSpacing;
        float boardHeight = (gridRows - 1) * gridSpacing;
        float startX = -boardWidth * 0.5f;
        float startY = boardHeight * 0.5f;

        for (int r = 0; r < gridRows; r++) {
            for (int c = 0; c < gridCols; c++) {
                String key = r + "," + c;
                if (hiddenSlots.contains(key)) continue;

                BoardSlot slot = new BoardSlot(r, c);
                float wx = startX + c * gridSpacing;
                float wy = startY - r * gridSpacing;
                slot.setWorldPos(wx, wy, 0f);

                boardSlots.add(slot);
                slotMap.put(key, slot);
            }
        }

        // Fixed Anchors
        JSONArray fixedArr = json.optJSONArray("fixedAnchors");
        if (fixedArr != null) {
            for (int i = 0; i < fixedArr.length(); i++) {
                JSONObject fa = fixedArr.optJSONObject(i);
                String id = fa.optString("id");
                int r = fa.optInt("row");
                int c = fa.optInt("col");

                Anchor anchor = new Anchor(id, true, Color.parseColor("#9CA3AF"));
                anchor.radius = slotRadius * 0.95f;
                BoardSlot slot = slotMap.get(r + "," + c);
                anchor.setSlot(slot);

                anchors.add(anchor);
                anchorMap.put(id, anchor);
            }
        }

        // Movable Anchors
        JSONArray movableArr = json.optJSONArray("movableAnchors");
        if (movableArr != null) {
            for (int i = 0; i < movableArr.length(); i++) {
                JSONObject ma = movableArr.optJSONObject(i);
                String id = ma.optString("id");
                int r = ma.optInt("row");
                int c = ma.optInt("col");
                String hex = ma.optString("color", "#00E676");

                Anchor anchor = new Anchor(id, false, Color.parseColor(hex));
                anchor.radius = slotRadius * 0.95f;
                BoardSlot slot = slotMap.get(r + "," + c);
                anchor.setSlot(slot);

                anchors.add(anchor);
                anchorMap.put(id, anchor);
            }
        }

        // Ropes
        JSONArray ropeArr = json.optJSONArray("ropes");
        if (ropeArr != null) {
            for (int i = 0; i < ropeArr.length(); i++) {
                JSONObject rp = ropeArr.optJSONObject(i);
                String id = rp.optString("id");
                String startId = rp.optString("startAnchorId");
                String endId = rp.optString("endAnchorId");
                String hex = rp.optString("color", "#00E676");
                float zOff = (float) rp.optDouble("initialZOffset", 0.05);

                Anchor aStart = anchorMap.get(startId);
                Anchor aEnd = anchorMap.get(endId);

                if (aStart != null && aEnd != null) {
                    RopePhysics physics = new RopePhysics(id, startId, endId, Color.parseColor(hex),
                            aStart.worldPos, aEnd.worldPos, 36, zOff);
                    physics.ropeRadius = slotRadius * 0.32f;
                    physicsEngine.addRope(physics);

                    float maxLength = aStart.worldPos.distance(aEnd.worldPos) + 2.25f * gridSpacing;
                    Rope rope = new Rope(id, aStart, aEnd, physics, Color.parseColor(hex), maxLength);
                    ropes.add(rope);
                }
            }
        }

        if (listener != null) {
            listener.onLevelLoaded(currentLevelNumber, timerSeconds, rewardCoins);
        }
    }

    public float getBoardHalfWidth() {
        return (gridCols - 1) * gridSpacing * 0.5f;
    }

    public float getBoardHalfDepth() {
        return (gridRows - 1) * gridSpacing * 0.5f;
    }

    public boolean isLevelActive() {
        return getCurrentLevel() != null && !isLevelFinished;
    }

    public void update(float dt) {
        if (!isLevelActive()) return;

        // Timer ticking
        if (isTimerRunning && timerSeconds > 0) {
            timerAccumulator += dt;
            if (timerAccumulator >= 1.0f) {
                timerAccumulator -= 1.0f;
                timerSeconds--;
                if (listener != null) {
                    listener.onTimerTick(timerSeconds);
                }
                if (timerSeconds <= 0) {
                    isTimerRunning = false;
                    isLevelFinished = true;
                    if (listener != null) {
                        listener.onLevelFailed();
                    }
                    return;
                }
            }
        }

        for (Rope rope : ropes) {
            if (!rope.isReleasing()) {
                rope.physics.setEndpoints(rope.startAnchor.worldPos, rope.endAnchor.worldPos);
            }
        }
        visibleFolds.clear();
        for (Rope rope : ropes) {
            if (rope.isReleasing()) continue;

            Vector3 start = rope.startAnchor.worldPos;
            Vector3 end = rope.endAnchor.worldPos;
            boolean draggingRope = draggedAnchor != null && rope.hasAnchor(draggedAnchor);
            if (draggedAnchor == null) {
                for (int i = rope.folds.size() - 1; i >= 0; i--) {
                    if (!rope.folds.get(i).stillEngaged()) rope.folds.remove(i);
                }
            }

            List<RopeFold> folds = draggingRope ? untangleDetector.previewFolds(rope, start, end) : rope.folds;
            prepareFoldGuides(folds, start, end);
            visibleFolds.addAll(engagedFolds);
            rope.physics.setFolds(foldGuides);
        }
        physicsEngine.step(Math.min(dt, 0.033f));
        for (RopeFold fold : visibleFolds) fold.bendCoverForRendering();

        for (int i = ropes.size() - 1; i >= 0; i--) {
            Rope rope = ropes.get(i);
            if (rope.isReleasing() && rope.advanceRelease(dt)) {
                ropes.remove(i);
                removeUnusedAnchor(rope.startAnchor);
                removeUnusedAnchor(rope.endAnchor);
            }
        }

        if (draggedAnchor == null && moveCount > 0 && physicsEngine.hasRopes()) {
            Set<Rope> tangled = untangleDetector.findTangledRopes(ropes);
            boolean startedRelease = false;
            for (Rope rope : ropes) {
                if (!rope.isReleasing() && rope.observeCrossing(tangled.contains(rope))) {
                    rope.startRelease(lastMovedAnchor);
                    physicsEngine.removeRope(rope.physics);
                    startedRelease = true;
                }
            }
            if (startedRelease && listener != null) listener.onRopesReleased();
            if (!physicsEngine.hasRopes()) isTimerRunning = false;
        }

        if (ropes.isEmpty()) {
            isLevelFinished = true;
            isTimerRunning = false;
            if (listener != null) {
                int rewardCoins = 50 + currentLevelNumber * 10;
                int nextLevelNumber = levelsArray.optJSONObject(getNextLevelIndex()).optInt("levelNumber", 1);
                listener.onLevelCompleted(currentLevelNumber, nextLevelNumber, rewardCoins);
            }
        }
    }

    private void removeUnusedAnchor(Anchor anchor) {
        for (Rope rope : ropes) {
            if (rope.hasAnchor(anchor)) return;
        }
        anchor.setSlot(null);
        anchors.remove(anchor);
        anchorMap.remove(anchor.id);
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

    public void recordDragPosition() {
        if (untangleDetector.recordDragPosition() && listener != null) listener.onRopeWrapped();
    }

    private void prepareFoldGuides(List<RopeFold> folds, Vector3 start, Vector3 end) {
        engagedFolds.clear();
        for (RopeFold fold : folds) {
            if (fold.stillEngaged()) engagedFolds.add(fold);
        }
        foldGuides.clear();
        RopeFold.addGuides(engagedFolds, start, end, foldGuides);
    }

    public boolean canReach(Anchor anchor, Vector3 target) {
        for (Rope rope : ropes) {
            if (rope.isReleasing() || !rope.hasAnchor(anchor)) continue;

            Vector3 start = rope.startAnchor == anchor ? target : rope.startAnchor.worldPos;
            Vector3 end = rope.endAnchor == anchor ? target : rope.endAnchor.worldPos;
            prepareFoldGuides(untangleDetector.previewFolds(rope, start, end), start, end);
            float length = foldGuides.isEmpty() ? start.distance(end) + 2f * rope.physics.ropeRadius
                    : rope.physics.foldedLength(start, end, foldGuides);
            if (length > rope.maxLength) return false;
        }
        return true;
    }

    public void limitDrag(Anchor anchor, Vector3 target) {
        if (canReach(anchor, target)) return;

        float reachable = 0f;
        float outside = 1f;
        Vector3 probe = new Vector3();
        Vector3 start = anchor.worldPos;
        for (int i = 0; i < 8; i++) {
            float mid = (reachable + outside) * 0.5f;
            probe.set(start.x + (target.x - start.x) * mid, start.y + (target.y - start.y) * mid, start.z);
            if (canReach(anchor, probe)) {
                reachable = mid;
            } else {
                outside = mid;
            }
        }
        target.set(start.x + (target.x - start.x) * reachable,
                start.y + (target.y - start.y) * reachable, start.z);
    }

    public void setDraggedAnchor(Anchor anchor) {
        pendingMove = anchor == null ? null : new MoveSnapshot();
        this.draggedAnchor = anchor;
        boolean covered = untangleDetector.beginDrag(anchor, ropes);
        physicsEngine.setLiftedAnchor(anchor != null && !covered ? anchor.id : null);
        if (anchor != null) {
            anchor.lifted = true;
            if (!covered) anchor.worldPos.z += slotRadius * 0.7f;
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

    public void registerMoveMade(Anchor anchor) {
        commitDragFolds(anchor);
        notifyMoveMade(anchor);
    }

    public void commitFoldsAtStartSlot(Anchor anchor) {
        if (commitDragFolds(anchor)) notifyMoveMade(anchor);
    }

    private boolean commitDragFolds(Anchor anchor) {
        boolean changed = false;
        for (Rope rope : ropes) {
            if (!rope.isReleasing() && rope.hasAnchor(anchor)) {
                List<RopeFold> folds = untangleDetector.previewFolds(
                        rope, rope.startAnchor.worldPos, rope.endAnchor.worldPos);
                changed |= !rope.folds.equals(folds);
                rope.folds.clear();
                for (RopeFold fold : folds) {
                    fold.lockDirection(rope);
                    rope.folds.add(fold);
                }
            }
        }
        return changed;
    }

    private void notifyMoveMade(Anchor anchor) {
        if (pendingMove != null) {
            if (moveHistory.size() == MAX_UNDO_MOVES) moveHistory.removeFirst();
            moveHistory.addLast(pendingMove);
            pendingMove = null;
        }
        lastMovedAnchor = anchor;
        moveCount++;
        if (listener != null) {
            listener.onMoveMade(moveCount);
        }
    }

    public void undoMove() {
        if (!isLevelActive() || draggedAnchor != null || moveHistory.isEmpty()) return;
        MoveSnapshot snapshot = moveHistory.removeLast();

        for (Anchor anchor : anchors) anchor.setSlot(null);
        anchors.clear();
        anchorMap.clear();
        for (int i = 0; i < snapshot.savedAnchors.size(); i++) {
            Anchor anchor = snapshot.savedAnchors.get(i);
            anchor.setSlot(snapshot.savedSlots.get(i));
            anchor.lifted = false;
            anchors.add(anchor);
            anchorMap.put(anchor.id, anchor);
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
        isTimerRunning = timerSeconds > 0 && physicsEngine.hasRopes();
        if (listener != null) listener.onMoveUndone(moveCount);
    }

    public int[] getLevelNumbers() {
        if (levelsArray == null) return new int[0];
        int[] numbers = new int[levelsArray.length()];
        for (int i = 0; i < numbers.length; i++) {
            numbers[i] = levelsArray.optJSONObject(i).optInt("levelNumber");
        }
        return numbers;
    }

    private int getNextLevelIndex() {
        return (currentLevelIndex + 1) % levelsArray.length();
    }

    public void loadNextLevel() {
        if (getCurrentLevel() == null) return;

        currentLevelIndex = getNextLevelIndex();
        buildLevelFromJsonObject(getCurrentLevel());
    }

    public void restartCurrentLevel() {
        loadLevel(currentLevelNumber);
    }

    public JSONObject getCurrentLevel() {
        if (levelsArray == null) return null;
        return levelsArray.optJSONObject(currentLevelIndex);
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