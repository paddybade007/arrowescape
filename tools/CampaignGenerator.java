package com.paddy.ropeescape.game;

import com.google.gson.Gson;
import com.paddy.ropeescape.physics.Vector3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Offline reverse construction and deterministic replay on the same slot coordinates as the app. */
public final class CampaignGenerator {
    private static final Path ASSET = Path.of("app/src/main/assets/levels.json");
    private static final int[] BOUNDARY = {1, 10, 50, 100, 250, 500, 750, 1000};
    private static final int[] ROPES = {5, 7, 12, 16, 22, 30, 40, 50};
    private static final int[] HOLES = {2, 4, 7, 10, 15, 20, 25, 35};
    private static final double[] COMPLEXITY = {.06, .10, .20, .35, .50, .70, .85, 1};
    private final int level, ropes, holes, rows, cols;
    private final double complexity;
    private final boolean challenge, master;
    private final Vector3[] points;
    private final float spacing;
    private final List<Integer> snake = new ArrayList<>();

    CampaignGenerator(int level) {
        this.level = level;
        int band = 1;
        while (level > BOUNDARY[band]) band++;
        double t = (level - BOUNDARY[band - 1]) / (double) (BOUNDARY[band] - BOUNDARY[band - 1]);
        ropes = interpolate(ROPES, band, t);
        holes = interpolate(HOLES, band, t);
        int total = 2 * ropes + holes;
        rows = (int) Math.ceil(Math.sqrt(total * 1.25));
        cols = (total + rows - 1) / rows;
        master = level % 50 == 0;
        challenge = level % 10 == 0;
        complexity = COMPLEXITY[band - 1] + (COMPLEXITY[band] - COMPLEXITY[band - 1])
                * t * t * (3 - 2*t);
        spacing = LevelManager.slotRadiusForGrid(rows, cols) * 2.5f;
        List<BoardSlot> slots = SlotLayout.create(level, rows, cols, spacing, total);
        points = slots.stream().map(s -> s.worldPos).toArray(Vector3[]::new);
        boolean backwards = false;
        for (int start = 0; start < total;) {
            int end = start + 1;
            while (end < total && points[end].y == points[start].y) end++;
            for (int i = start; i < end; i++) snake.add(backwards ? end - 1 - (i - start) : i);
            backwards = !backwards;
            start = end;
        }
    }

    private static int interpolate(int[] values, int band, double t) {
        return (int) Math.round(values[band - 1] + t * (values[band] - values[band - 1]));
    }

    static final class Board {
        final int[] start, end, home;
        final boolean[] fixed;
        int crossings, depth, moveFloor, moves, escapes;
        double score;

        Board(int n) {
            start = new int[n];
            end = new int[n];
            home = new int[n];
            fixed = new boolean[n];
        }
    }

    private float side(int a, int b, int p) {
        return (points[b].x - points[a].x) * (points[p].y - points[a].y)
                - (points[b].y - points[a].y) * (points[p].x - points[a].x);
    }

    private boolean crosses(int a, int b, int c, int d) {
        float epsilon = 1e-4f * spacing * spacing;
        return oppositeSides(side(a, b, c), side(a, b, d), epsilon)
                && oppositeSides(side(c, d, a), side(c, d, b), epsilon);
    }

    private static boolean oppositeSides(float first, float second, float epsilon) {
        return (first > epsilon && second < -epsilon) || (second > epsilon && first < -epsilon);
    }

    // Strictly clear of foreign peg footprints as well as crossing centerlines.
    private boolean near(int a, int b, int p) {
        float dx = points[b].x - points[a].x, dy = points[b].y - points[a].y;
        float x = points[p].x - points[a].x, y = points[p].y - points[a].y;
        float t = Math.max(0, Math.min(1, (x*dx + y*dy) / (dx*dx + dy*dy)));
        x -= t*dx;
        y -= t*dy;
        return x*x + y*y < .16f * spacing * spacing;
    }

    private boolean blocks(int a, int b, int c, int d) {
        return crosses(a,b,c,d) || near(a,b,c) || near(a,b,d) || near(c,d,a) || near(c,d,b);
    }

    private Board scramble(Random rng) {
        Board b = new Board(ropes);
        List<Integer> tiles = new ArrayList<>();
        for (int i = 0; i < ropes; i++) tiles.add(i);
        for (int i = 0; i < holes; i++) tiles.add(-1);
        Collections.shuffle(tiles, rng);
        List<Integer> empty = new ArrayList<>();
        int slot = 0;
        for (int tile : tiles) {
            int a = snake.get(slot++);
            if (tile < 0) {
                empty.add(a);
                continue;
            }
            int other = snake.get(slot++);
            boolean flip = rng.nextBoolean();
            b.start[tile] = flip ? other : a;
            b.home[tile] = b.end[tile] = flip ? a : other;
            b.fixed[tile] = rng.nextDouble() < .15 + .80 * complexity;
        }
        // Later placements may occupy earlier landing sites. Restore in descending order.
        int[] owner = new int[points.length];
        int[] depth = new int[ropes];
        Arrays.fill(owner, -1);
        for (int i = 0; i < ropes; i++) {
            for (int j = 0; j < i; j++) {
                if (blocks(b.start[i], b.home[i], b.start[j], b.home[j])) return null;
            }
            owner[b.home[i]] = i;
        }
        double span = 2.3 + 2.3 * complexity + (master ? .5 : challenge ? .25 : 0);
        for (int i = 0; i < ropes; i++) {
            double best = Double.NEGATIVE_INFINITY;
            int pick = -1;
            for (int j = 0; j < empty.size(); j++) {
                int to = empty.get(j);
                double distance = points[b.start[i]].distance(points[to]) / spacing;
                if (distance > span + 2 || distance < 1.1) continue;
                int edges = 0, covers = 0;
                for (int k = 0; k < ropes; k++) {
                    if (k == i) continue;
                    if (crosses(b.start[i], to, b.start[k], b.end[k])) edges++;
                    if (near(b.start[i], to, b.start[k]) || near(b.start[i], to, b.end[k])) covers++;
                }
                int predecessor = owner[to];
                double value = rng.nextDouble() * 2.5 - Math.abs(distance - span) * .45
                        - Math.abs(edges - (1 + 2 * complexity)) * .7 - covers * 1.4;
                if (predecessor >= 0) value += Math.min(depth[predecessor], 5) * (.12 + complexity * .36);
                if (value > best) {
                    best = value;
                    pick = j;
                }
            }
            if (pick < 0) continue;
            int to = empty.set(pick, b.end[i]);
            b.end[i] = to;
            depth[i] = owner[to] < 0 ? 1 : depth[owner[to]] + 1;
        }
        return b;
    }

    private boolean clear(int a, int dest, int rope, Board b, int[] ends, boolean[] active) {
        for (int j = 0; j < ropes; j++) {
            if (j != rope && active[j] && blocks(a, dest, b.start[j], ends[j])) return false;
        }
        return true;
    }

    private boolean measure(Board b) {
        int[] ends = b.end.clone();
        boolean[] occupied = new boolean[points.length], active = new boolean[ropes];
        Arrays.fill(active, true);
        int[] owner = new int[points.length], depth = new int[ropes];
        Arrays.fill(owner, -1);
        boolean[] matched = new boolean[ropes];
        boolean[] crossed = new boolean[ropes];
        for (int i = 0; i < ropes; i++) {
            occupied[b.start[i]] = occupied[ends[i]] = true;
            owner[ends[i]] = i;
            for (int j = 0; j < i; j++) {
                if (!crosses(b.start[i], ends[i], b.start[j], ends[j])) continue;
                b.crossings++;
                crossed[i] = crossed[j] = true;
                // Disjoint crossing pairs require distinct moves in the straight-cord model.
                if (!matched[i] && !matched[j]) {
                    matched[i] = matched[j] = true;
                    b.moveFloor++;
                }
            }
        }
        for (boolean tangled : crossed) {
            if (!tangled) return false;
        }
        if (b.moveFloor < Math.max(1, (int)(ropes * (.17 + .13 * complexity)))) return false;
        for (int i = ropes - 1; i >= 0; i--) {
            int blocker = owner[b.home[i]];
            depth[i] = blocker > i ? depth[blocker] + 1 : 1;
            b.depth = Math.max(b.depth, depth[i]);
            for (int slot = 0; slot < points.length; slot++) {
                if (!occupied[slot] && (clear(b.start[i],slot,i,b,ends,active)
                        || (!b.fixed[i] && clear(ends[i],slot,i,b,ends,active)))) {
                    b.escapes++;
                    break;
                }
            }
        }
        // Replay the inverse, including automatic releases and both freed sockets.
        for (int i = ropes - 1; i >= 0; i--) {
            if (!active[i] || ends[i] == b.home[i]) continue;
            if (occupied[b.home[i]]) return false;
            occupied[ends[i]] = false;
            occupied[b.home[i]] = true;
            ends[i] = b.home[i];
            b.moves++;
            for (int j = 0; j < ropes; j++) {
                if (active[j] && clear(b.start[j],ends[j],j,b,ends,active)) {
                    active[j] = false;
                    occupied[b.start[j]] = occupied[ends[j]] = false;
                }
            }
        }
        for (boolean remaining : active) if (remaining) return false;
        b.score = ropes + .35 * holes + 1.4 * b.crossings + 1.7 * b.depth
                + 2.5 * b.moveFloor + b.moves + 1.8 * (ropes - b.escapes);
        return b.moves >= b.moveFloor && b.depth >= 2
                && b.crossings >= Math.max(2, (int)(ropes * (.42 + .45 * complexity)));
    }

    private int[] pack(Board b) {
        int[] record = new int[3 + 2*ropes];
        record[0] = rows;
        record[1] = cols;
        record[2] = -holes;
        for (int i = 0; i < ropes; i++) {
            record[3 + 2*i] = b.fixed[i] ? ~b.start[i] : b.start[i];
            record[4 + 2*i] = b.end[i];
        }
        return record;
    }

    private static String geometryKey(int[] board) {
        long[] lines = new long[(board.length - 3) / 2];
        for (int i = 0; i < lines.length; i++) {
            int a = board[3 + 2*i], b = board[4 + 2*i];
            if (a < 0) a = ~a;
            lines[i] = ((long)Math.min(a,b) << 32) | Math.max(a,b);
        }
        Arrays.sort(lines);
        return Arrays.toString(lines);
    }

    private static void advance(LevelManager game, int ticks) {
        for (int tick = 0; tick < ticks && game.isLevelActive(); tick++) {
            game.update(com.paddy.ropeescape.physics.FixedStepClock.STEP_SECONDS);
        }
    }

    private static boolean drag(LevelManager game, Anchor pin, BoardSlot to) {
        if (to.isOccupied || game.findHitAnchor(pin.worldPos) != pin) return false;
        game.setDraggedAnchor(pin);
        if (game.getDraggedAnchor() != pin) return false;
        advance(game, 5);
        float x = pin.worldPos.x, y = pin.worldPos.y;
        for (int frame = 1; frame <= 8; frame++) {
            game.moveDraggedAnchor(x + (to.worldPos.x - x) * frame / 8f,
                    y + (to.worldPos.y - y) * frame / 8f);
            advance(game, 1);
        }
        if (!game.animateDraggedAnchorDrop(to)) return false;
        advance(game, 28);
        return true;
    }

    private boolean replayPhysics(Board board) {
        int[][] levels = new int[level][];
        levels[level - 1] = pack(board);
        LevelManager game = new LevelManager(levels);
        game.loadLevel(level);
        List<Rope> initial = new ArrayList<>(game.getRopes());
        advance(game, 8);
        for (int i = ropes - 1; i >= 0; i--) {
            Rope rope = initial.get(i);
            if (rope.isReleasing() || board.end[i] == board.home[i]) continue;
            BoardSlot to = game.getBoardSlots().get(board.home[i]);
            if (to.isOccupied) advance(game, 30);
            if (!rope.isReleasing() && !drag(game, rope.endAnchor, to)) return false;
        }
        advance(game, 100);
        // Curves occasionally catch on pegs even with all chords back at home.
        Random random = new Random(level);
        for (int step = 0; game.isLevelActive() && step < 3 * ropes + 10; step++) {
            Anchor chosen = null;
            BoardSlot landing = null;
            double best = Double.POSITIVE_INFINITY;
            for (Rope rope : game.getRopes()) {
                if (rope.isReleasing()) continue;
                for (int end = 0; end < 2; end++) {
                    Anchor pin = end == 0 ? rope.endAnchor : rope.startAnchor;
                    if (pin.isFixed()) continue;
                    Vector3 other = end == 0 ? rope.startAnchor.worldPos : rope.endAnchor.worldPos;
                    for (BoardSlot slot : game.getBoardSlots()) {
                        if (slot.isOccupied) continue;
                        // A longer pull can open a fold that survives a short direct drop.
                        double length = other.distanceSquared(slot.worldPos);
                        double score = (step % 3 == 0 ? -length : length) * (.5 + random.nextDouble())
                                + .15 * pin.worldPos.distanceSquared(slot.worldPos);
                        if (score >= best) continue;
                        boolean blocked = false;
                        for (Rope obstacle : game.getRopes()) {
                            if (obstacle == rope || obstacle.isReleasing()) continue;
                            if (Vector3.segmentSegmentDistanceSquared(other, slot.worldPos,
                                    obstacle.startAnchor.worldPos, obstacle.endAnchor.worldPos, null)
                                    < game.getSlotRadius() * game.getSlotRadius()) {
                                blocked = true;
                                break;
                            }
                        }
                        if (!blocked) {
                            best = score;
                            chosen = pin;
                            landing = slot;
                        }
                    }
                }
            }
            if (chosen == null) break;
            if (!drag(game, chosen, landing)) return false;
            advance(game, 30);
        }
        advance(game, 60);
        return game.getRopes().isEmpty();
    }

    private Board choose(int retry) {
        Random random = new Random(910009L * level + 1000000007L * retry);
        double target = ropes * (4.65 + 2.7 * complexity + (master ? 1.0 : challenge ? .55 : 0));
        Board best = null;
        for (int attempt = 0; attempt < 12000; attempt++) {
            Board candidate = scramble(random);
            if (candidate == null || !measure(candidate)) continue;
            if (best == null || Math.abs(candidate.score - target) < Math.abs(best.score - target)) {
                best = candidate;
            }
            if (attempt >= 30 && best != null && Math.abs(best.score - target) <= Math.max(6, .12*target)) return best;
        }
        return null;
    }

    private record Certificate(int retry, int[] record) {}

    private Certificate certify(int firstTry) {
        for (int retry = firstTry; retry < firstTry + 100; retry++) {
            Board board = choose(retry);
            if (board != null && replayPhysics(board)) return new Certificate(retry, pack(board));
        }
        throw new IllegalStateException("Engine could not clear level " + level);
    }

    private static String sourceRevision() throws Exception {
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        digest.update(Files.readAllBytes(Path.of("tools/CampaignGenerator.java")));
        Path root = Path.of("app/src/main/java/com/paddy/ropeescape");
        for (String dir : List.of("physics", "game")) {
            try (var files = Files.list(root.resolve(dir))) {
                for (Path p : files.sorted().toList()) digest.update(Files.readAllBytes(p));
            }
        }
        return java.util.HexFormat.of().formatHex(digest.digest()).substring(0, 24);
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 1 && args[0].equals("replay")) {
            for (int i = 1; i < args.length; i++) {
                CampaignGenerator g = new CampaignGenerator(Integer.parseInt(args[i]));
                if (!g.replayPhysics(g.choose(0))) throw new IllegalStateException("Failed level " + g.level);
                System.out.println("Engine cleared level " + g.level);
            }
            return;
        }
        boolean generate = args.length == 1 && args[0].equals("generate");
        if (!generate && !(args.length == 1 && args[0].equals("verify"))) {
            throw new IllegalArgumentException("Expected generate or verify");
        }
        Path seedFile = Path.of("tools/campaign-seeds.json");
        Gson gson = new Gson();
        int size = LevelManager.FINAL_LEVEL;
        int[][] levels = generate ? new int[size][] : gson.fromJson(Files.readString(ASSET), int[][].class);
        int[] seeds = generate ? new int[size] : gson.fromJson(Files.readString(seedFile), int[].class);
        if (levels.length != size || seeds.length != size) throw new IllegalStateException("Campaign length");
        // Resume costly generation only for exactly the same simulation and generator sources.
        Path cache = Path.of("build/campaign", sourceRevision());
        if (generate) Files.createDirectories(cache);
        AtomicInteger done = new AtomicInteger();
        IntStream.range(0, size).parallel().forEach(i -> {
            CampaignGenerator g = new CampaignGenerator(i + 1);
            if (generate) {
                Certificate win;
                Path entry = cache.resolve(i + ".json");
                try {
                    if (Files.exists(entry)) {
                        win = gson.fromJson(Files.readString(entry), Certificate.class);
                    } else {
                        win = g.certify(0);
                        Path partial = Files.createTempFile(cache, "level-" + i, ".tmp");
                        Files.writeString(partial, gson.toJson(win));
                        Files.move(partial, entry, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (java.io.IOException error) {
                    throw new java.io.UncheckedIOException(error);
                }
                seeds[i] = win.retry();
                levels[i] = win.record();
            } else {
                Board board = g.choose(seeds[i]);
                if (!Arrays.equals(levels[i], g.pack(board)) || !g.replayPhysics(board)) {
                    throw new IllegalStateException("Invalid campaign certificate for level " + (i + 1));
                }
            }
            int count = done.incrementAndGet();
            if (count % 10 == 0) System.out.println("Engine validated " + count + "/" + size);
        });
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < size; i++) {
            while (!seen.add(geometryKey(levels[i]))) {
                if (!generate) throw new IllegalStateException("Duplicate level " + (i + 1));
                Certificate win = new CampaignGenerator(i + 1).certify(seeds[i] + 1);
                seeds[i] = win.retry();
                levels[i] = win.record();
            }
        }
        if (generate) {
            String[] rows = Arrays.stream(levels).map(Arrays::toString).toArray(String[]::new);
            Files.writeString(seedFile, Arrays.toString(seeds) + "\n");
            Files.writeString(ASSET, "[\n  " + String.join(",\n  ", rows) + "\n]\n");
        }
    }
}
