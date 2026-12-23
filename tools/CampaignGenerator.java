package com.paddy.ropeescape.game;

import com.google.gson.Gson;
import com.paddy.ropeescape.physics.FixedStepClock;
import com.paddy.ropeescape.physics.Vector3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.concurrent.atomic.AtomicInteger;

/** Offline search: reject weak geometry, then require an actual win in the game simulation. */
public final class CampaignGenerator {
    private static final int TIERS = 8;
    private static final int PER_TIER = LevelManager.FINAL_LEVEL / TIERS;
    private static final Path ASSET = Path.of("app/src/main/assets/levels.json");
    private static final int INVALID = -1;
    private static final int CROSS = 1;
    private static final int CLEAR = 0;

    private final int count;
    private final int cols;
    private final int rows;
    private final int slots;
    private final int tier;
    private final int fixed;
    private final int[] lines;
    private final byte[][] relations;

    CampaignGenerator(int tier) {
        this.tier = tier;
        count = 5 + tier;
        cols = 4 + (tier >= 1 ? 1 : 0) + (tier >= 5 ? 1 : 0);
        rows = 5 + tier - (cols - 4);
        slots = rows * cols;
        fixed = Math.min(count - 1, tier + 1);
        // Encode a line by its two slot indices. Precompute geometry once per grid.
        lines = IntStream.range(0, slots * slots)
                .filter(i -> i / slots < i % slots && distance(i / slots, i % slots) >= 2)
                .toArray();
        relations = new byte[lines.length][lines.length];
        for (int i = 0; i < lines.length; i++) {
            for (int j = 0; j <= i; j++) {
                int a = lines[i] / slots, b = lines[i] % slots;
                int c = lines[j] / slots, d = lines[j] % slots;
                relations[i][j] = relations[j][i] = (byte) relation(a, b, c, d);
            }
        }
    }

    private int distance(int a, int b) {
        int dx = a % cols - b % cols, dy = a / cols - b / cols;
        return dx * dx + dy * dy;
    }

    private int side(int a, int b, int p) {
        return (b % cols - a % cols) * (p / cols - a / cols)
                - (b / cols - a / cols) * (p % cols - a % cols);
    }

    private boolean tooClose(int a, int b, int p) {
        int len = distance(a, b);
        int from = distance(a, p), to = distance(b, p);
        if (from == 0 || to == 0) return true;
        if (from >= len + to || to >= len + from) return false;
        int area = side(a, b, p);
        return area * area < 0.21 * len;
    }

    private int relation(int a, int b, int c, int d) {
        if (tooClose(a, b, c) || tooClose(a, b, d)
                || tooClose(c, d, a) || tooClose(c, d, b)) return INVALID;
        return side(a, b, c) * side(a, b, d) < 0 && side(c, d, a) * side(c, d, b) < 0
                ? CROSS : CLEAR;
    }

    // Each edge requires moving at least one of its ropes in the straight-line model.
    private static int cover(int[] graph, int active) {
        for (int remaining = active; remaining != 0; remaining &= remaining - 1) {
            int i = Integer.numberOfTrailingZeros(remaining);
            int neighbors = graph[i] & active;
            if (neighbors != 0) {
                return Math.min(1 + cover(graph, active ^ (1 << i)),
                        Integer.bitCount(neighbors) + cover(graph, active & ~neighbors));
            }
        }
        return 0;
    }

    private int target(int index) {
        return count - 1 + tier + (index >= PER_TIER / 2 ? 1 : 0);
    }

    private int[] generate(Random random, int index) {
        int[] selected = new int[count];
        int[] graph = new int[count];
        int goal = target(index);
        for (int trial = 0; trial < 20000; trial++) {
            int used = 0, crossings = 0;
            Arrays.fill(graph, 0);
            // Grow one connected tangle, keeping enough intersections for later additions.
            for (int draw = 0; draw < 350 && used < count; draw++) {
                int candidate = random.nextInt(lines.length);
                int mask = 0;
                boolean valid = true;
                for (int j = 0; j < used; j++) {
                    int type = relations[candidate][selected[j]];
                    if (type == INVALID) {
                        valid = false;
                        break;
                    }
                    if (type == CROSS) mask |= 1 << j;
                }
                if (!valid || (used > 0 && mask == 0)) continue;
                int total = crossings + Integer.bitCount(mask);
                int left = count - used - 1;
                if (total + left > goal || total + left * 4 < goal) continue;
                if (left == 0 && total != goal) continue;
                selected[used] = candidate;
                graph[used] = mask;
                for (int j = 0; j < used; j++) {
                    if ((mask & (1 << j)) != 0) graph[j] |= 1 << used;
                }
                crossings = total;
                used++;
            }
            if (used < count || cover(graph, (1 << count) - 1) < count / 2) continue;
            int[] layout = new int[3 + 2 * count];
            layout[0] = rows;
            layout[1] = cols;
            for (int i = 0; i < count; i++) {
                int j = i + random.nextInt(count - i);
                int line = lines[selected[j]];
                selected[j] = selected[i];
                boolean flip = random.nextBoolean();
                layout[3 + 2 * i] = flip ? line / slots : line % slots;
                layout[4 + 2 * i] = flip ? line % slots : line / slots;
            }
            while (Integer.bitCount(layout[2]) < fixed) layout[2] |= 1 << random.nextInt(count);
            return layout;
        }
        throw new IllegalStateException("Search exhausted for tier " + tier + ", board " + index);
    }

    // Ignore colors, rope order, direction, fixed flags, reflections, rotations and translations.
    private String key(int[] layout) {
        String best = null;
        int[] pairs = new int[count];
        for (int transform = 0; transform < 8; transform++) {
            int minX = cols, minY = rows;
            for (int i = 3; i < layout.length; i++) {
                int x = layout[i] % cols, y = layout[i] / cols;
                minX = Math.min(minX, (transform & 1) == 0 ? x : cols - 1 - x);
                minY = Math.min(minY, (transform & 2) == 0 ? y : rows - 1 - y);
            }
            for (int i = 0; i < count; i++) {
                int a = transformed(layout[3 + 2 * i], transform, minX, minY);
                int b = transformed(layout[4 + 2 * i], transform, minX, minY);
                pairs[i] = Math.min(a, b) * 256 + Math.max(a, b);
            }
            Arrays.sort(pairs);
            String k = Arrays.toString(pairs);
            if (best == null || best.compareTo(k) > 0) best = k;
        }
        return best;
    }

    private int transformed(int slot, int transform, int minX, int minY) {
        int x = slot % cols, y = slot / cols;
        x = ((transform & 1) == 0 ? x : cols - 1 - x) - minX;
        y = ((transform & 2) == 0 ? y : rows - 1 - y) - minY;
        return (transform & 4) == 0 ? 16 * x + y : 16 * y + x;
    }

    private int pathObstructions(LevelManager game, Rope moved, Vector3 a, Vector3 b) {
        float clearance = game.getSlotRadius();
        int obstructions = 0;
        for (Rope rope : game.getRopes()) {
            if (rope == moved || rope.isReleasing()) continue;
            Vector3 c = rope.startAnchor.currentSlot.worldPos;
            Vector3 d = rope.endAnchor.currentSlot.worldPos;
            if (Vector3.segmentSegmentDistanceSquared(a, b, c, d, null) < clearance * clearance) {
                obstructions++;
            }
        }
        return obstructions;
    }

    private static void advance(LevelManager game, int frames) {
        for (int i = 0; i < frames && game.isLevelActive(); i++) game.update(FixedStepClock.STEP_SECONDS);
    }

    private boolean move(LevelManager game, Random random, Map<String, Set<String>> attempted,
                         boolean detours) {
        Anchor chosen = null;
        BoardSlot target = null;
        float best = Float.POSITIVE_INFINITY;
        int ropeCount = game.getRopes().size();
        boolean explore = attempted != null;
        int offset = explore ? random.nextInt(ropeCount) : 0;
        Set<String> tried = null;
        if (explore) {
            StringBuilder state = new StringBuilder();
            for (Anchor pin : game.getAnchors()) {
                state.append(pin.id).append('@').append(pin.currentSlot.key).append(';');
            }
            tried = attempted.computeIfAbsent(state.toString(), ignored -> new HashSet<>());
        }
        for (int i = 0; i < ropeCount; i++) {
            Rope rope = game.getRopes().get((i + offset) % ropeCount);
            if (rope.isReleasing()) continue;
            for (int end = 0; end < 2; end++) {
                Anchor pin = end == 0 ? rope.endAnchor : rope.startAnchor;
                if (pin.isFixed()) continue;
                Vector3 other = (end == 0 ? rope.startAnchor : rope.endAnchor).currentSlot.worldPos;
                Vector3 origin = pin.currentSlot.worldPos;
                for (BoardSlot candidate : game.getBoardSlots()) {
                    if (candidate.isOccupied || (tried != null && tried.contains(pin.id + ":" + candidate.key))) {
                        continue;
                    }
                    Vector3 point = candidate.worldPos;
                    int obstructions = pathObstructions(game, rope, other, point);
                    if (!explore && obstructions != 0) continue;
                    float score = other.distanceSquared(point) * 10f + origin.distanceSquared(point);
                    if (explore) score = score * (0.3f + 2f * random.nextFloat()) + obstructions * 5000f;
                    if (score >= best) continue;
                    best = score;
                    chosen = pin;
                    target = candidate;
                }
            }
            if (!explore && chosen != null) break;
        }
        if (chosen == null || game.findHitAnchor(chosen.worldPos) != chosen) return false;
        if (tried != null) tried.add(chosen.id + ":" + target.key);
        int previous = game.getMoveCount();
        game.setDraggedAnchor(chosen);
        Vector3 from = new Vector3(chosen.worldPos);
        Vector3 to = target.worldPos;
        if (detours && random.nextInt(3) == 0) {
            float edgeX = Math.copySign(game.getBoardHalfWidth() + game.getSlotRadius(),
                    random.nextBoolean() ? 1f : -1f);
            float edgeY = Math.copySign(game.getBoardHalfDepth() + game.getSlotRadius(),
                    random.nextBoolean() ? 1f : -1f);
            Vector3 corner = new Vector3(edgeX, edgeY, 0f);
            drag(game, from, corner);
            from = corner;
        }
        drag(game, from, to);
        if (!game.animateDraggedAnchorDrop(target)) return false;
        advance(game, 31);
        return game.getMoveCount() == previous + 1;
    }

    private static void drag(LevelManager game, Vector3 from, Vector3 to) {
        for (int frame = 1; frame <= 12; frame++) {
            float t = frame / 12f;
            game.moveDraggedAnchor(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t);
            advance(game, 1);
        }
    }

    private int solve(int[] layout, int number, boolean verify) {
        int[][] levels = new int[LevelManager.FINAL_LEVEL][];
        levels[number - 1] = layout;
        LevelManager game = new LevelManager(levels);
        Random random = new Random(number);
        int attempts = verify ? 52 : 1;
        for (int attempt = 0; attempt < attempts; attempt++) {
            game.loadLevel(number);
            advance(game, 12);
            Map<String, Set<String>> attempted = attempt > 0 ? new HashMap<>() : null;
            int limit = attempted == null ? count + 3 : 5 * count;
            for (int step = 0; step < limit; step++) {
                if (game.getRopes().stream().allMatch(Rope::isReleasing)) {
                    advance(game, 30);
                    if (game.getRopes().isEmpty()) return game.getMoveCount();
                    break;
                }
                if (!move(game, random, attempted, attempt >= 16)) break;
            }
        }
        return 0;
    }

    private void check(int[] board, int index) {
        if (board.length != 3 + count * 2 || board[0] != rows || board[1] != cols
                || Integer.bitCount(board[2]) != fixed || (board[2] >>> count) != 0) {
            throw new IllegalStateException("Invalid board dimensions");
        }
        boolean[] occupied = new boolean[slots];
        int[] graph = new int[count];
        int edges = 0;
        for (int i = 0; i < count; i++) {
            int a = board[3 + 2 * i], b = board[4 + 2 * i];
            if (occupied[a] || occupied[b] || a == b) throw new IllegalStateException("Occupied peg");
            occupied[a] = occupied[b] = true;
            for (int j = 0; j < i; j++) {
                int type = relation(a, b, board[3 + 2 * j], board[4 + 2 * j]);
                if (type == INVALID) throw new IllegalStateException("Blocked peg");
                if (type == CROSS) {
                    graph[i] |= 1 << j;
                    graph[j] |= 1 << i;
                    edges++;
                }
            }
        }
        int reached = 1;
        for (int pass = 0; pass < count; pass++) {
            for (int i = 0; i < count; i++) if ((reached & (1 << i)) != 0) reached |= graph[i];
        }
        if (edges != target(index) || Integer.bitCount(reached) != count
                || cover(graph, reached) < count / 2) throw new IllegalStateException("Weak crossing graph");
    }

    private double run(int[][] campaign, boolean verify) {
        int limit = PER_TIER;
        Set<String> keys = new HashSet<>();
        AtomicInteger tried = new AtomicInteger();
        AtomicInteger solved = new AtomicInteger();
        int[] steps = new int[limit];
        Random[] seeds = new Random[limit];
        for (int index = 0; index < limit; index++) {
            seeds[index] = new Random(1000003L * (tier * PER_TIER + index + 1));
        }

        // Each level owns its seed. Resolve any symmetry collisions in index order.
        int offset = tier * PER_TIER;
        while (true) {
            IntStream.range(0, limit).parallel().filter(i -> steps[i] == 0).forEach(index -> {
                int level = offset + index;
                for (int attempt = 0; attempt < 200; attempt++) {
                    int[] board = verify ? campaign[level] : generate(seeds[index], index);
                    check(board, index);
                    tried.incrementAndGet();
                    int moves = solve(board, level + 1, verify);
                    if (moves >= (verify ? 1 : count / 2)) {
                        if (solved.incrementAndGet() % 25 == 0) {
                            System.out.println("Tier " + (tier + 1) + " solved " + solved + " in " + tried);
                        }
                        steps[index] = moves;
                        campaign[level] = board;
                        return;
                    }
                    if (verify) break;
                }
                throw new IllegalStateException("Unsolved level " + (level + 1));
            });
            keys.clear();
            for (int i = 0; i < limit; i++) {
                if (!keys.add(key(campaign[offset + i]))) {
                    if (verify) throw new IllegalStateException("Duplicate level " + (offset + i + 1));
                    steps[i] = 0;
                }
            }
            if (keys.size() == limit) break;
        }
        double averageMoves = Arrays.stream(steps).average().orElseThrow();
        System.out.printf("Tier %d: %d boards, %d ropes, %d empty, %d-%d crossings, %.2f moves, %d attempts%n",
                tier + 1, limit, count, slots - 2 * count, target(0), target(limit - 1),
                averageMoves, tried.get());
        return averageMoves;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 1 || !(args[0].equals("verify") || args[0].equals("generate"))) {
            throw new IllegalArgumentException("Expected verify or generate");
        }
        boolean verify = args[0].equals("verify");
        int[][] levels = verify ? new Gson().fromJson(Files.readString(ASSET), int[][].class)
                : new int[LevelManager.FINAL_LEVEL][];
        if (levels.length != TIERS * PER_TIER) throw new IllegalStateException("Campaign length");
        double previousMoves = 0;
        int previousHoles = 0, previousCrossings = 0;
        for (int tier = 0; tier < TIERS; tier++) {
            CampaignGenerator generator = new CampaignGenerator(tier);
            double moves = generator.run(levels, verify);
            int holes = generator.slots - 2 * generator.count;
            if (moves <= previousMoves || holes <= previousHoles || generator.target(0) <= previousCrossings) {
                throw new IllegalStateException("Difficulty regression in tier " + (tier + 1));
            }
            previousHoles = holes;
            previousMoves = moves;
            previousCrossings = generator.target(PER_TIER - 1);
        }
        if (!verify) {
            String[] rows = Arrays.stream(levels).map(Arrays::toString).toArray(String[]::new);
            Files.writeString(ASSET, "[\n  " + String.join(",\n  ", rows) + "\n]\n");
        }
    }
}
