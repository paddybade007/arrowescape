package com.paddy.arrowescape;
import java.util.*;
public final class Puzzle {
 public static final int CLASSIC_LEVEL_COUNT = LevelConfig.COUNT;
 static final int LEGACY_CAMPAIGN_COUNT = 500;
 public static final class Cell {
    public final int row, column;

    private Cell(int row, int column) {
        this.row = row;
        this.column = column;
    }

    @Override public boolean equals(Object other) {
        if (!(other instanceof Cell)) return false;
        Cell cell = (Cell) other;
        return row == cell.row && column == cell.column;
    }

    @Override public int hashCode() { return 31 * row + column; }

    @Override public String toString() { return "(" + row + "," + column + ")"; }
 }

 public static final class Arrow {
    public final List<Cell> cells;
    public final int dx, dy, color;
    public boolean gone;

    private Arrow(List<Cell> cells, int dx, int dy, int color) {
        this.cells = Collections.unmodifiableList(cells);
        this.dx = dx;
        this.dy = dy;
        this.color = color;
    }
 }
 public final int n, rows, columns;
 private final boolean[] active; public final ArrayList<Arrow> arrows=new ArrayList<>();
 public static final String[] SHAPES={"Heart","Star","Butterfly","Diamond","Crescent","Rocket","Cat","Fish","Tree","Flower","Shield","Lightning","Hourglass","Crown","Bird","Ring","Kite","Mushroom","Cloud","Spiral", "Nova", "Twin Orbit", "Phoenix", "Labyrinth", "Figure Eight",
         "Square", "Hexagon", "Circle", "Dog", "Truck", "Car", "Cross", "Space Invader", "House", "Elephant", "Turtle", "Rabbit", "Castle",
         "Airplane", "Sailboat", "Mountain", "Leaf", "Letter H", "Left Staircase", "Right Staircase", "Panda"};
 private static final int ORIGINAL_SHAPES = 20;
 private static final int SHARED_SHAPES = 24;
 public final String name;
 private final Cell[][] grid;
 private final Arrow[][] cellOwners;
 final boolean wovenPaths;
 final int layoutVersion;
 static final int SQUARE = 25;
 private static final int SHAPED_CAMPAIGN_LAYOUT = 4;
 private static final int OPENING_LAYOUT = 5;
 static final int CAMPAIGN_LAYOUT = 6;
 private static final int[] MILESTONE_SHAPES = {
         26, 27, 28, 29, 30, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13,
         14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24
 };
 public Puzzle(int level) {
    this(level, CAMPAIGN_LAYOUT);
 }

 Puzzle(int level, boolean legacyLayout) {
    this(level, legacyLayout ? 0 : CAMPAIGN_LAYOUT);
 }

 Puzzle(int level, int savedLayoutVersion) {
    this(gridSizeForLayout(level, savedLayoutVersion),
            savedLayoutVersion >= SHAPED_CAMPAIGN_LAYOUT ? priorMilestoneShape(level)
                    : savedLayoutVersion == 0 ? legacyClassicShape(level) : priorClassicShape(level),
            savedLayoutVersion >= SHAPED_CAMPAIGN_LAYOUT ? 0 : (level - 1) / ORIGINAL_SHAPES,
            savedLayoutVersion >= CAMPAIGN_LAYOUT ? LevelConfig.of(level).seed() : 71237L * level, level,
            savedLayoutVersion >= SHAPED_CAMPAIGN_LAYOUT ? "" : level % 25 == 0 ? "Boss · " : level % 10 == 0 ? "Showcase · " : "",
            level <= WOVEN_LEVEL_COUNT ? savedLayoutVersion : 0,
            savedLayoutVersion >= CAMPAIGN_LAYOUT ? LevelConfig.of(level) : null, null);
 }

 static int classicGridSize(int level) {
    if (level <= 15) return 10 + ((level - 1) / 5) * 2 + Math.min(1, ((level - 1) % 5) / 2);
    return 17 + (level - 1) / 2;
 }

 private static int gridSizeForLayout(int level, int version) {
    if (version >= OPENING_LAYOUT) return classicGridSize(level);
    if (version == SHAPED_CAMPAIGN_LAYOUT) return 17 + (level - 1) / 2;
    return legacyClassicGridSize(level);
 }

 private static int legacyClassicGridSize(int level) {
    int expansion = level > 200 ? 2 : 0;
    int milestone = level % 25 == 0 ? 4 : level % 10 == 0 ? 2 : 0;
    return 17 + 2 * ((level - 1) / 40) + expansion + milestone;
 }

 static int classicShape(int level) { return LevelConfig.of(level).shape(); }

 private static int priorMilestoneShape(int level) {
    return level % 5 == 0 ? MILESTONE_SHAPES[(level / 5 - 1) % MILESTONE_SHAPES.length] : SQUARE;
 }

 private static int priorClassicShape(int level) {
    if (level <= WOVEN_LEVEL_COUNT && level % 40 == 0 && level % 25 != 0) return 24;
    return legacyClassicShape(level);
 }

 private static int legacyClassicShape(int level) {
    if (level % 25 == 0) return 22 + (level / 25 - 1) % 2;
    if (level % 10 == 0) return 20 + (level / 10 - 1) % 2;
    return (level - 1) % ORIGINAL_SHAPES;
 }

 static Puzzle daily(int day) {
    Random random = new Random(day * 0x9e3779b9L);
    int difficulty = 1 + random.nextInt(160);
    return new Puzzle(15 + 2 * (difficulty / 40), random.nextInt(SHARED_SHAPES),
            random.nextInt(20), random.nextLong(), difficulty, "", 0);
 }

 static Puzzle endless(int stage) {
    int difficulty = Math.min(stage, 240);
    return new Puzzle(15 + 2 * (difficulty / 35), (stage - 1) % SHARED_SHAPES,
            (stage - 1) / SHARED_SHAPES % 30, stage * 0x6a09e667L, difficulty, "", 0);
 }

 private Puzzle(int size, int shape, int variant, long seed, int level, String prefix, int layoutVersion) {
    this(size, shape, variant, seed, level, prefix, layoutVersion, null, null);
 }

 static Puzzle generateCampaign(LevelConfig config, long seed) {
    return new Puzzle(0, config.shape(), 0, seed, config.level(), "", CAMPAIGN_LAYOUT, config, null);
 }

 Puzzle(LevelDefinition definition) {
    this(0, definition.config().shape(), 0, definition.seed(), definition.config().level(), "",
            CAMPAIGN_LAYOUT, definition.config(), definition);
 }

 private Puzzle(int size, int shape, int variant, long seed, int level, String prefix, int layoutVersion,
                LevelConfig config, LevelDefinition definition) {
    rows = config == null ? size : config.rows();
    columns = config == null ? size : config.columns();
    n = Math.max(rows, columns);
    grid = new Cell[rows][columns];
    for (int row = 0; row < rows; row++) {
        for (int column = 0; column < columns; column++) grid[row][column] = new Cell(row, column);
    }
    this.layoutVersion = layoutVersion;
    wovenPaths = layoutVersion != 0;
    name = layoutVersion >= SHAPED_CAMPAIGN_LAYOUT
            ? SHAPES[config == null ? shape : config.shape()] + " · " + rows + "×" + columns
            : prefix + SHAPES[shape] + " · " + (variant + 1);
    Random r = definition == null ? new Random(seed) : null;
    boolean[] free = config == null ? new boolean[n * n] : ShapeMaskGenerator.cells(config);
    double angle = variant * .035;
    double cosine = Math.cos(angle);
    double sine = Math.sin(angle);
    if (config == null) {
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double a = (x - (n - 1) / 2.0) / (n / 2.0);
                double b = (y - (n - 1) / 2.0) / (n / 2.0);
                free[y * n + x] = mask(shape, a * cosine - b * sine, a * sine + b * cosine, variant);
            }
        }
    }
    active = free.clone();
    if (definition != null) {
        for (LevelDefinition.ArrowData data : definition.arrows()) {
            List<Cell> cells = new ArrayList<>(data.cells().length);
            for (int cell : data.cells()) cells.add(grid[cell / columns][cell % columns]);
            arrows.add(new Arrow(cells, data.dx(), data.dy(), data.color()));
        }
    } else if (layoutVersion >= 2) {
        generateLayeredPaths(free, r, level, layoutVersion);
    } else if (wovenPaths) {
        generateWoven(free, r, level);
    } else {
 int[] dx={1,-1,0,0},dy={0,0,1,-1}; while(true){ArrayList<int[]> candidates=new ArrayList<>(); for(int i=0;i<free.length;i++)if(free[i])for(int d=0;d<4;d++){int x=i%n+dx[d],y=i/n+dy[d];boolean clear=true;while(in(x,y)){if(free[y*n+x]){clear=false;break;}x+=dx[d];y+=dy[d];}if(clear)candidates.add(new int[]{i,d});} if(candidates.isEmpty())break; int[] c=candidates.get(r.nextInt(candidates.size())); int head=c[0],d=c[1]; ArrayList<Integer> path=new ArrayList<>();path.add(head);free[head]=false;int x=head%n-dx[d],y=head/n-dy[d]; if(in(x,y)&&free[y*n+x]){int p=y*n+x;path.add(p);free[p]=false;int max=3+r.nextInt(5+level/35);while(path.size()<max){int last=path.get(path.size()-1);ArrayList<Integer> next=new ArrayList<>();for(int k=0;k<4;k++){int xx=last%n+dx[k],yy=last/n+dy[k];if(in(xx,yy)&&free[yy*n+xx])next.add(yy*n+xx);}if(next.isEmpty())break;int p2=next.get(r.nextInt(next.size()));path.add(p2);free[p2]=false;}} arrows.add(createArrow(path,dx[d],dy[d],r.nextInt(8))); }
    }
    cellOwners = new Arrow[rows][columns];
    for (Arrow arrow : arrows) {
        for (Cell cell : arrow.cells) cellOwners[cell.row][cell.column] = arrow;
    }
 }

 // Generation uses row-major scratch buffers to preserve the original seeded traversal order.
 private Arrow createArrow(List<Integer> indices, int dx, int dy, int color) {
    List<Cell> cells = new ArrayList<>(indices.size());
    for (int index : indices) cells.add(grid[index / columns][index % columns]);
    return new Arrow(cells, dx, dy, color);
 }

 Arrow arrowAt(int row, int column) {
    return in(column, row) ? cellOwners[row][column] : null;
 }
 private static final int[] DX = {1, -1, 0, 0};
 private static final int[] DY = {0, 0, 1, -1};
 static final int WOVEN_LEVEL_COUNT = LEGACY_CAMPAIGN_COUNT;

 static int difficultyBand(int level) {
    if (level <= 20) return 0;
    if (level <= 50) return 1;
    if (level <= 100) return 2;
    return level <= 150 ? 3 : 4;
 }

 private static int advancedDifficultyBand(int level) {
    if (level <= 10) return 1;
    if (level <= 20) return 2;
    if (level <= 50) return 3;
    if (level <= 100) return 4;
    if (level <= 150) return 5;
    if (level <= 200) return 6;
    return Math.min(12, 6 + (level - 150) / 50);
 }

 static int lengthGroup(int size) {
    if (size <= 3) return 0;
    if (size <= 6) return 1;
    return size <= 10 ? 2 : 3;
 }

 private int[][] buildNeighbors(int cellCount) {
    int[][] neighbors = new int[cellCount][4];
    for (int cell = 0; cell < cellCount; cell++) {
        for (int dir = 0; dir < 4; dir++) {
            int x = cell % columns + DX[dir];
            int y = cell / columns + DY[dir];
            neighbors[cell][dir] = in(x, y) ? y * columns + x : -1;
        }
    }

    return neighbors;
 }

 private static void findExits(boolean[] free, int[][] neighbors, ArrayList<Integer> exits) {
    exits.clear();
    // Only choose an outward ray free of remaining cells. Earlier arrows
    // may obstruct that ray, which creates dependencies without cycles.
    for (int head = 0; head < free.length; head++) {
        if (!free[head]) continue;
        for (int dir = 0; dir < 4; dir++) {
            int next = neighbors[head][dir];
            while (next >= 0 && !free[next]) next = neighbors[next][dir];
            if (next < 0) exits.add(head * 4 + dir);
        }
    }
 }

 private void generateLayeredPaths(boolean[] free, Random random, int level, int version) {
    int band = version >= 3 ? advancedDifficultyBand(level) : difficultyBand(level);
    int[][] neighbors = buildNeighbors(free.length);
    ArrayList<Integer> exits = new ArrayList<>();
    ExitFrontier frontier = version >= SHAPED_CAMPAIGN_LAYOUT ? new ExitFrontier() : null;
    int[] owners = new int[free.length];
    Arrays.fill(owners, -1);
    int[] depths = new int[free.length];
    int[] seen = new int[free.length];
    int[] lengthCounts = new int[4];
    int[] directionCounts = new int[4];
    // Reserve part of the small-arrow quota for gaps that cannot fit a longer path.
    boolean campaign = version >= CAMPAIGN_LAYOUT;
    int[] goals = campaign ? new int[]{5, 38, 40, 17} : new int[]{6, 41, 38, 15};
    int[] minimums = {3, 4, 7, 11};
    int[] maximums = {3, 6, 10, 13 + band + (campaign ? level / 30 : 0)};
    int[] trial = new int[maximums[3]];
    int[] best = new int[trial.length];
    int stamp = 0;
    while (true) {
        if (frontier == null) {
            findExits(free, neighbors, exits);
            if (exits.isEmpty()) break;
        }
        int nextIndex = arrows.size();
        int preferred = 0;
        for (int group = 1; group < goals.length; group++) {
            if (goals[group] * (nextIndex + 1) - lengthCounts[group] * 100
                    > goals[preferred] * (nextIndex + 1) - lengthCounts[preferred] * 100) preferred = group;
        }

        double bestScore = Double.NEGATIVE_INFINITY;
        int bestSize = 0, bestDirection = 0, bestDepth = 0;
        int inspected = frontier == null ? Math.min(56, exits.size()) : n <= 64 ? 32 : 12;
        for (int attempt = 0; attempt < inspected; attempt++) {
            int exit;
            if (frontier != null) {
                exit = frontier.sample(free, neighbors, random);
                if (exit < 0) break;
            } else {
                int index = attempt + random.nextInt(exits.size() - attempt);
                Collections.swap(exits, attempt, index);
                exit = exits.get(attempt);
            }
            int head = exit / 4;
            int direction = exit % 4;
            int desired = attempt % 5 == 4 ? random.nextInt(goals.length) : preferred;
            int limit = minimums[desired] + random.nextInt(maximums[desired] - minimums[desired] + 1);
            int size = growTrial(free, neighbors, head, direction, limit, trial, random, campaign);
            int group = lengthGroup(size);
            int bends = countBends(trial, size);
            int depth = 0, blockers = 0, mixedSizes = 0;
            stamp++;
            int rayLimit = frontier == null ? n : 32;
            for (int cell = neighbors[head][direction]; cell >= 0 && rayLimit > 0;
                 cell = neighbors[cell][direction], rayLimit--) {
                int owner = owners[cell];
                if (owner < 0 || seen[owner] == stamp) continue;
                seen[owner] = stamp;
                blockers++;
                depth = Math.max(depth, depths[owner] + 1);
                int blockerGroup = lengthGroup(arrows.get(owner).cells.size());
                if (Math.abs(blockerGroup - group) >= 2) mixedSizes++;
            }
            int fragments = strandedCells(free, neighbors, trial, size);
            double score = (group == preferred ? 21 : -4 * Math.abs(group - preferred))
                    + (size == 1 ? -10 : 0) + size * .28 - fragments * 7
                    + Math.min(bends, group < 2 ? 2 : 5) * (.55 + .18 * band)
                    + Math.min(depth, 2 + 2 * band) * (.30 + .80 * band)
                    + Math.min(blockers, 4) * (.25 + .30 * band) + Math.min(mixedSizes, 3) * .55
                    - directionCounts[direction] * .28;
            if (campaign) {
                score += depth * 2.0;
                score += blockers * 1.5;
                score += bends * 0.8;
            } else {
                double depthWeight = Math.min(3, level / 55d);
                score += Math.min(depth, 4 + level / 15) * depthWeight;
                score += Math.min(bends, 7) * level / 170d;
                if (depth > 0 && level < 25) score -= depth * (25 - level) * .23;
            }
            for (int i = 0; i < size; i++) free[trial[i]] = true;
            if (score > bestScore) {
                bestScore = score;
                bestSize = size;
                bestDirection = direction;
                bestDepth = depth;
                System.arraycopy(trial, 0, best, 0, size);
            }
        }

        if (bestSize == 0) break;
        ArrayList<Integer> cells = new ArrayList<>(bestSize);
        for (int i = 0; i < bestSize; i++) {
            int cell = best[i];
            cells.add(cell);
            free[cell] = false;
            owners[cell] = nextIndex;
        }
        depths[nextIndex] = bestDepth;
        lengthCounts[lengthGroup(bestSize)]++;
        directionCounts[bestDirection]++;
        arrows.add(createArrow(cells, DX[bestDirection], DY[bestDirection], random.nextInt(8)));
    }
 }

 // Each row and column contributes its two outermost free cells.
 // A cursor only advances inward after a path has been committed.
 private final class ExitFrontier {
    private final int[] edges = new int[(rows + columns) * 2];
    private int count = edges.length;

    ExitFrontier() {
        if (layoutVersion < CAMPAIGN_LAYOUT) {
            for (int i = 0; i < n; i++) {
                edges[i * 4] = (i * n + n - 1) * 4;
                edges[i * 4 + 1] = i * n * 4 + 1;
                edges[i * 4 + 2] = ((n - 1) * n + i) * 4 + 2;
                edges[i * 4 + 3] = i * 4 + 3;
            }
        } else {
            for (int row = 0; row < rows; row++) {
                edges[row * 2] = (row * columns + columns - 1) * 4;
                edges[row * 2 + 1] = row * columns * 4 + 1;
            }
            for (int col = 0; col < columns; col++) {
                int i = rows * 2 + col * 2;
                edges[i] = ((rows - 1) * columns + col) * 4 + 2;
                edges[i + 1] = col * 4 + 3;
            }
        }
    }

    int sample(boolean[] free, int[][] neighbors, Random random) {
        while (count > 0) {
            int index = random.nextInt(count);
            int edge = edges[index];
            int direction = edge % 4;
            int head = edge / 4;
            while (head >= 0 && !free[head]) head = neighbors[head][direction ^ 1];
            if (head >= 0) {
                edges[index] = head * 4 + direction;
                return edges[index];
            }
            edges[index] = edges[--count];
        }
        return -1;
    }
 }

 private void generateWoven(boolean[] free, Random random, int level) {
    int[][] neighbors = buildNeighbors(free.length);

    int[] counts = new int[3];
    ArrayList<Integer> exits = new ArrayList<>();
    boolean[] occupied = new boolean[free.length];
    int[] trial = new int[11 + level / 30];
    int[] best = new int[trial.length];
    while (true) {
        findExits(free, neighbors, exits);
        if (exits.isEmpty()) break;

        int total = arrows.size() + 1;
        int longNeed = total * 7 - counts[2] * 10;
        int mediumNeed = total * 3 - counts[1] * 10;
        boolean preferLong = longNeed >= mediumNeed;
        double bestScore = Double.NEGATIVE_INFINITY;
        int bestSize = 0;
        int bestDirection = 0;
        int inspected = Math.min(48, exits.size());
        for (int attempt = 0; attempt < inspected; attempt++) {
            int index = attempt + random.nextInt(exits.size() - attempt);
            Collections.swap(exits, attempt, index);
            int exit = exits.get(attempt);
            int dir = exit % 4;
            int limit = preferLong ? trial.length - random.nextInt(3) : 4 + random.nextInt(3);
            int size = growTrial(free, neighbors, exit / 4, dir, limit, trial, random, false);
            int bends = countBends(trial, size);
            int kind = pathKind(size, bends);
            int fragments = strandedCells(free, neighbors, trial, size);
            double score = (kind == (preferLong ? 2 : 1) ? 18 : kind == 0 ? -15 : 5)
                    + size * .55 + Math.min(bends, 5) * .8 - fragments * 8
                    + rayObstructions(occupied, neighbors, trial[0], dir) * (.15 + level / 250.0);
            for (int i = 0; i < size; i++) free[trial[i]] = true;
            if (score > bestScore) {
                bestScore = score;
                bestSize = size;
                bestDirection = dir;
                System.arraycopy(trial, 0, best, 0, size);
            }
        }

        ArrayList<Integer> path = new ArrayList<>(bestSize);
        for (int i = 0; i < bestSize; i++) {
            path.add(best[i]);
            free[best[i]] = false;
            occupied[best[i]] = true;
        }
        counts[pathKind(bestSize, countBends(best, bestSize))]++;
        arrows.add(createArrow(path, DX[bestDirection], DY[bestDirection], random.nextInt(8)));
    }
    absorbShortPaths(counts[0], trial.length + 4);
 }

 private static int rayObstructions(boolean[] occupied, int[][] neighbors, int head, int dir) {
    int count = 0;
    for (int cell = neighbors[head][dir]; cell >= 0 && count < 4; cell = neighbors[cell][dir]) {
        if (occupied[cell]) count++;
    }
    return count;
 }

 private void absorbShortPaths(int shortCount, int maximumLength) {
    // Moving cells to an earlier arrow cannot add an obstruction to a later
    // exit. The recipient's own exit ray still has to stay clear of the graft.
    for (int index = arrows.size() - 1; index > 0 && shortCount * 10 > arrows.size(); index--) {
        Arrow gap = arrows.get(index);
        if (gap.cells.size() >= 4) continue;
        int recipient = -1;
        ArrayList<Cell> mergedPath = null;
        int priority = 0;
        for (int earlier = 0; earlier < index; earlier++) {
            Arrow arrow = arrows.get(earlier);
            int length = arrow.cells.size() + gap.cells.size();
            if (length < 4 || length > maximumLength || crossesExit(arrow, gap.cells)) continue;
            Cell tail = arrow.cells.get(arrow.cells.size() - 1);
            boolean adjacent = adjacent(tail, gap.cells.get(0));
            boolean reversed = !adjacent && adjacent(tail, gap.cells.get(gap.cells.size() - 1));
            if (!adjacent && !reversed) continue;
            ArrayList<Cell> combined = new ArrayList<>(arrow.cells);
            append(combined, gap.cells, reversed);
            int bends = 0;
            for (int i = 2; i < combined.size(); i++) {
                Cell last = combined.get(i);
                Cell middle = combined.get(i - 1);
                Cell first = combined.get(i - 2);
                if (last.row - middle.row != middle.row - first.row
                        || last.column - middle.column != middle.column - first.column) bends++;
            }
            if (length >= 7 && bends < 2) continue;
            int score = length >= 7 && arrow.cells.size() < 7 ? 3 : arrow.cells.size() < 4 ? 2 : 1;
            if (score > priority) {
                recipient = earlier;
                mergedPath = combined;
                priority = score;
                if (score == 3) break;
            }
        }
        if (recipient >= 0) {
            Arrow original = arrows.get(recipient);
            if (original.cells.size() < 4) shortCount--;
            arrows.set(recipient, new Arrow(mergedPath, original.dx, original.dy, original.color));
            arrows.remove(index);
            shortCount--;
        }
    }
 }

 private boolean adjacent(Cell first, Cell second) {
    return Math.abs(first.column - second.column) + Math.abs(first.row - second.row) == 1;
 }

 private boolean crossesExit(Arrow arrow, List<Cell> cells) {
    Cell head = arrow.cells.get(0);
    for (Cell cell : cells) {
        int x = cell.column - head.column;
        int y = cell.row - head.row;
        if (arrow.dx != 0 ? y == 0 && x * arrow.dx > 0 : x == 0 && y * arrow.dy > 0) return true;
    }
    return false;
 }

 private static void append(List<Cell> path, List<Cell> suffix, boolean reverse) {
    for (int i = 0; i < suffix.size(); i++) {
        path.add(suffix.get(reverse ? suffix.size() - 1 - i : i));
    }
 }

 private static int growTrial(boolean[] free, int[][] neighbors, int head, int dir,
                              int limit, int[] path, Random random, boolean campaign) {
    path[0] = head;
    free[head] = false;
    int cell = neighbors[head][dir ^ 1];
    if (cell < 0 || !free[cell]) return 1;
    int size = 2;
    path[1] = cell;
    free[cell] = false;
    int lastDir = dir ^ 1;
    int straightPenalty = campaign ? 12 : 3;
    while (size < limit) {
        int bestDirection = -1;
        int bestScore = Integer.MAX_VALUE;
        for (int direction = 0; direction < 4; direction++) {
            int next = neighbors[cell][direction];
            if (next < 0 || !free[next]) continue;
            // Consume narrow pockets before their entrances and prefer bends
            // when choices have similar room to continue.
            int onward = degree(free, neighbors[next]);
            int score = onward * 7 + (direction == lastDir ? straightPenalty : 0) + random.nextInt(6);
            if (onward == 0 && size < limit - 1) score += 23;
            if (score < bestScore) {
                bestScore = score;
                bestDirection = direction;
            }
        }
        if (bestDirection < 0) break;
        cell = neighbors[cell][bestDirection];
        free[cell] = false;
        path[size++] = cell;
        lastDir = bestDirection;
    }
    return size;
 }

 private static int strandedCells(boolean[] free, int[][] neighbors, int[] path, int size) {
    int stranded = 0;
    for (int i = 0; i < size; i++) {
        for (int next : neighbors[path[i]]) {
            if (next >= 0 && free[next] && degree(free, neighbors[next]) == 0) stranded++;
        }
    }
    return stranded;
 }

 private static int degree(boolean[] free, int[] neighbors) {
    int degree = 0;
    for (int next : neighbors) if (next >= 0 && free[next]) degree++;
    return degree;
 }

 private static int countBends(int[] path, int size) {
    int bends = 0;
    for (int i = 2; i < size; i++) {
        if (path[i] - path[i - 1] != path[i - 1] - path[i - 2]) bends++;
    }
    return bends;
 }

 private static int pathKind(int size, int bends) {
    if (size >= 7 && bends >= 2) return 2;
    return size >= 4 ? 1 : 0;
 }

 boolean in(int x,int y){return x>=0&&y>=0&&x<columns&&y<rows;}
 boolean activeAt(int row, int column) { return in(column, row) && active[row * columns + column]; }
 public static final class Block {
    final Arrow arrow;
    final Cell cell;

    Block(Arrow arrow, Cell cell) {
        this.arrow = arrow;
        this.cell = cell;
    }
 }

 public boolean clear(Arrow arrow) {
    return firstBlock(arrow) == null;
 }

 Block firstBlock(Arrow arrow) {
    Cell head = arrow.cells.get(0);
    int column = head.column + arrow.dx;
    int row = head.row + arrow.dy;
    while (in(column, row)) {
        Arrow other = cellOwners[row][column];
        if (other != null && !other.gone) return new Block(other, grid[row][column]);
        column += arrow.dx;
        row += arrow.dy;
    }
    return null;
 }
 public int remaining(){int k=0;for(Arrow a:arrows)if(!a.gone)k++;return k;}
 static boolean mask(int s,double x,double y,int v){double a=Math.abs(x),b=Math.abs(y),q=x*x+y*y,t=Math.atan2(y,x);switch(s){case 0:double yy=-y+.15;return Math.pow(x*x+yy*yy-.55,3)-x*x*yy*yy*yy<0;case 1:return Math.sqrt(q)<.65+.24*Math.cos(5*t+Math.PI/2);case 2:return a<.13&&b<.85||Math.pow((a-.43)/.42,2)+Math.pow(y/.77,2)<1;case 3:return a+b<.98;case 4:return q<.82&&(x-.37)*(x-.37)+(y+.13)*(y+.13)>.55;case 5:return a<.33&&b<.8||y>.25&&a<.68&&a<y+.1;case 6:return q<.65||y<-.35&&a>.32&&a<.72&&y>-.95;case 7:return x*x/.56+y*y/.36<1||x<-.48&&b<(-x-.38);case 8:return y>.55&&a<.18||y<.62&&a<(y+.95)*.53;case 9:return Math.sqrt(q)<.65+.20*Math.cos(6*t);case 10:return y<.1&&a<.75&&y>-.8||y>=.1&&a<.8-y*.8;case 11:return y<0&&x>-.35&&x<.55-y*.2||y>=0&&x<.25&&x>-.65+y*.6;case 12:return a<.18+b*.7&&b<.87;case 13:return y>.15&&y<.65&&a<.83||y<=.15&&y>-.8&&Math.cos(x*12)>.1+y&&a<.83;case 14:return q<.48||x>.25&&y<.2&&y>-.22||x<-.25&&y>0&&y<.7;case 15:return q<.85&&q>.19;case 16:return a<.85*(1-b)&&b<.95||a<.12&&y>.5;case 17:return y<.1&&x*x+(y+.05)*(y+.05)<.75||y>=0&&y<.85&&a<.28;case 18:return (x+.45)*(x+.45)+(y+.05)*(y+.05)<.24||q<.42||(x-.48)*(x-.48)+y*y<.25;case 19:return q<.85&&(Math.sin(2.5*Math.sqrt(q)*Math.PI-t)>0||q<.12);
        case 20:return Math.sqrt(q)<.57+.34*Math.cos(8*t) || q<.20;
        case 21:return Math.abs(Math.hypot(x-.34,y)-.48)<.15
                || Math.abs(Math.hypot(x+.34,y)-.48)<.15;
        case 22:return a<.19 && y>-.76 && y<.85
                || y<.32 && a>.13 && a<.89 && Math.abs(y+.66*a+.05)<.24
                || y>.15 && a<.60 && Math.abs(y-.76*a-.30)<.15;
        case 23:return Math.max(a,b)<.92 && (Math.max(a,b)>.71
                || Math.max(a,b)<.55 && Math.max(a,b)>.34
                || a<.17 && b<.74 || b<.18 && a<.73);
        case 24:return Math.abs(Math.hypot(x, y + .39) - .32) < .15
                || Math.abs(Math.hypot(x, y - .34) - .38) < .15;
        case SQUARE: return a <= 1 && b <= 1;
        case 26: return a < .91 && b < .79 && a + b * .57 < .94;
        case 27: return q < .88;
        case 28: return dog(x, y);
        case 29: return truck(x, y);
        case 30: return car(x, y);
        default:return false;}}

 private static boolean dog(double x, double y) {
    return x > -.58 && x < .47 && y > -.22 && y < .32
            || x > .28 && x < .68 && y > -.67 && y < .12
            || x > .58 && x < .91 && y > -.43 && y < -.16
            || x > .30 && x < .47 && y > -.90 && y < -.52
            || (Math.abs(x + .44) < .12 || Math.abs(x - .32) < .12) && y >= .24 && y < .73
            || x > -.88 && x < -.52 && Math.abs(y - (.85 * x + .45)) < .10;
 }

 private static boolean truck(double x, double y) {
    return x > -.92 && x < .28 && y > -.64 && y < .24
            || x >= .24 && x < .90 && y > -.45 && y < .24 && x < .92 - Math.max(0, -.12 - y)
            || y > .11 && y < .34 && Math.abs(x) < .92
            || wheels(x, y);
 }

 private static boolean car(double x, double y) {
    return Math.abs(x) < .92 && y > -.12 && y < .30
            || y > -.55 && y <= -.12 && x > -.65 - y * .55 && x < .71 + y * .65
            || wheels(x, y);
 }

 private static boolean wheels(double x, double y) {
    double wheelX = Math.abs(x) - .57;
    return wheelX * wheelX + (y - .34) * (y - .34) < .045;
 }
}
