package com.paddy.ropeescape.gfx;

import com.paddy.ropeescape.game.Rope;
import com.paddy.ropeescape.physics.Vector3;

import java.util.ArrayList;
import java.util.List;

/** Caches projected crossing pairs. Camera depth decides which surface gets the contact shadow. */
final class RopeCrossingLighting {
    static final int MAX_SPOTS = 12;
    private static final int SEGMENTS_PER_BLOCK = 7;
    private final List<ProjectedRope> projected = new ArrayList<>();
    private Pair[][] pairs = new Pair[0][];
    private int previousCount;
    private boolean projectionChanged = true;

    static final class ProjectedRope {
        private Rope rope;
        private long revision;
        private boolean changed;
        // Projected x and y use screen-height units. Depth is reciprocal clip w in 3D, world height in 2D.
        private float[] points = new float[0];
        private float[] segmentBounds = new float[0];
        private float[] blockBounds = new float[0];
        private int pointCount;
        private float radius;
        private boolean perspective;
        final float[] spots = new float[MAX_SPOTS * 4];
        final float[] depthLimits = new float[MAX_SPOTS];
        int spotCount;

        private void project(Rope rope, long revision, float[] matrix, float aspect) {
            this.rope = rope;
            perspective = matrix[11] != 0f;
            this.revision = revision;
            Vector3[] source = rope.getRenderPoints();
            radius = rope.physics.ropeRadius * rope.getReleaseScale();
            pointCount = source == null ? 0 : source.length;
            if (pointCount < 2) return;
            if (points.length < pointCount * 3) {
                points = new float[pointCount * 3];
                segmentBounds = new float[(pointCount - 1) * 4];
                blockBounds = new float[blockCount() * 4];
            }

            for (int i = 0; i < pointCount; i++) {
                Vector3 p = source[i];
                int point = i * 3;
                float w = matrix[7] * p.y + matrix[11] * p.z + matrix[15];
                if (w <= 0f) {
                    pointCount = 0;
                    return;
                }
                float scale = 1f / w;
                points[point] = aspect * (matrix[0] * p.x + matrix[4] * p.y
                        + matrix[8] * p.z + matrix[12]) * scale;
                points[point + 1] = (matrix[5] * p.y + matrix[9] * p.z + matrix[13]) * scale;
                points[point + 2] = perspective ? scale : p.z;
                if (i > 0) {
                    int segment = i - 1;
                    int bounds = segment * 4;
                    int block = (segment / SEGMENTS_PER_BLOCK) * 4;
                    float x0 = points[point - 3];
                    float y0 = points[point - 2];
                    float x1 = points[point];
                    float y1 = points[point + 1];
                    segmentBounds[bounds] = Math.min(x0, x1);
                    segmentBounds[bounds + 1] = Math.max(x0, x1);
                    segmentBounds[bounds + 2] = Math.min(y0, y1);
                    segmentBounds[bounds + 3] = Math.max(y0, y1);
                    if (segment % SEGMENTS_PER_BLOCK == 0) {
                        System.arraycopy(segmentBounds, bounds, blockBounds, block, 4);
                    } else {
                        blockBounds[block] = Math.min(blockBounds[block], segmentBounds[bounds]);
                        blockBounds[block + 1] = Math.max(blockBounds[block + 1], segmentBounds[bounds + 1]);
                        blockBounds[block + 2] = Math.min(blockBounds[block + 2], segmentBounds[bounds + 2]);
                        blockBounds[block + 3] = Math.max(blockBounds[block + 3], segmentBounds[bounds + 3]);
                    }
                }
            }
        }

        private int blockCount() {
            return (pointCount + SEGMENTS_PER_BLOCK - 2) / SEGMENTS_PER_BLOCK;
        }

        private void addSpot(float x, float y, float inverseWidth, float strength, float depthLimit) {
            if (spotCount == MAX_SPOTS) return;
            depthLimits[spotCount] = depthLimit;
            int offset = spotCount++ * 4;
            spots[offset] = x;
            spots[offset + 1] = y;
            spots[offset + 2] = inverseWidth;
            spots[offset + 3] = strength;
        }
    }

    private static final class Pair {
        final float[] spots = new float[MAX_SPOTS * 4];
        final boolean[] onFirst = new boolean[MAX_SPOTS];
        final float[] depthLimits = new float[MAX_SPOTS];
        int count;

        void add(float x, float y, float width, float strength, boolean firstIsLower, float depthLimit) {
            float inverseWidth = 1f / width;
            for (int i = 0; i < count; i++) {
                int offset = i * 4;
                float dx = (spots[offset] - x) * inverseWidth;
                float dy = (spots[offset + 1] - y) * inverseWidth;
                if (onFirst[i] == firstIsLower && dx * dx + dy * dy < 0.08f) return;
            }
            int offset = count * 4;
            spots[offset] = x;
            spots[offset + 1] = y;
            spots[offset + 2] = inverseWidth;
            spots[offset + 3] = strength;
            depthLimits[count] = depthLimit;
            onFirst[count++] = firstIsLower;
        }
    }

    void invalidateProjection() {
        projectionChanged = true;
    }

    void update(List<Rope> ropes, float[] viewProjection, float aspect, float focalLength) {
        int count = ropes.size();
        boolean dirty = count != previousCount || projectionChanged;
        ensureCapacity(count);
        for (int i = 0; i < count; i++) {
            Rope rope = ropes.get(i);
            ProjectedRope cache = projected.get(i);
            long revision = rope.getRenderRevision();
            cache.changed = projectionChanged || i >= previousCount
                    || cache.rope != rope || cache.revision != revision;
            if (cache.changed) {
                cache.project(rope, revision, viewProjection, aspect);
                dirty = true;
            }
        }
        if (!dirty) return;

        for (int i = 0; i < count; i++) projected.get(i).spotCount = 0;
        for (int i = 0; i < count; i++) {
            ProjectedRope first = projected.get(i);
            for (int j = i; j < count; j++) {
                ProjectedRope second = projected.get(j);
                Pair pair = pairs[i][j];
                if (first.changed || second.changed) {
                    findCrossings(first, second, pair, focalLength);
                }
                for (int k = 0; k < pair.count; k++) {
                    ProjectedRope lower = pair.onFirst[k] ? first : second;
                    int offset = k * 4;
                    lower.addSpot(pair.spots[offset], pair.spots[offset + 1],
                            pair.spots[offset + 2], pair.spots[offset + 3], pair.depthLimits[k]);
                }
            }
        }
        for (int i = count; i < previousCount; i++) projected.get(i).rope = null;
        previousCount = count;
        projectionChanged = false;
    }

    ProjectedRope get(int index) {
        return projected.get(index);
    }

    private void ensureCapacity(int count) {
        if (count <= pairs.length) return;
        int oldCapacity = pairs.length;
        int capacity = Math.max(count, oldCapacity * 2);
        Pair[][] grown = new Pair[capacity][capacity];
        for (int i = 0; i < capacity; i++) {
            if (i >= oldCapacity) projected.add(new ProjectedRope());
            for (int j = i; j < capacity; j++) {
                grown[i][j] = j < oldCapacity ? pairs[i][j] : new Pair();
            }
        }
        pairs = grown;
    }

    private static void findCrossings(ProjectedRope first, ProjectedRope second, Pair pair,
                                      float focalLength) {
        pair.count = 0;
        if (first.pointCount < 2 || second.pointCount < 2) return;
        boolean sameRope = first == second;
        for (int aBlock = 0; aBlock < first.blockCount(); aBlock++) {
            int aStart = aBlock * SEGMENTS_PER_BLOCK;
            int aEnd = Math.min(aStart + SEGMENTS_PER_BLOCK, first.pointCount - 1);
            for (int bBlock = sameRope ? aBlock : 0; bBlock < second.blockCount(); bBlock++) {
                if (!overlaps(first.blockBounds, aBlock * 4, second.blockBounds, bBlock * 4)) continue;
                int bStart = bBlock * SEGMENTS_PER_BLOCK;
                int bEnd = Math.min(bStart + SEGMENTS_PER_BLOCK, second.pointCount - 1);
                for (int i = aStart; i < aEnd; i++) {
                    // Nearby samples of one cord are neighbors, even in a tight bend.
                    for (int j = sameRope ? Math.max(i + 4, bStart) : bStart; j < bEnd; j++) {
                        if (!overlaps(first.segmentBounds, i * 4, second.segmentBounds, j * 4)) continue;
                        intersect(first, i * 3, second, j * 3, pair, focalLength);
                        if (pair.count == MAX_SPOTS) return;
                    }
                }
            }
        }
    }

    private static boolean overlaps(float[] a, int i, float[] b, int j) {
        return a[i] <= b[j + 1] && a[i + 1] >= b[j]
                && a[i + 2] <= b[j + 3] && a[i + 3] >= b[j + 2];
    }

    private static void intersect(ProjectedRope first, int i, ProjectedRope second, int j,
                                  Pair pair, float focalLength) {
        float[] a = first.points;
        float[] b = second.points;
        float ax = a[i + 3] - a[i];
        float ay = a[i + 4] - a[i + 1];
        float bx = b[j + 3] - b[j];
        float by = b[j + 4] - b[j + 1];
        float determinant = ax * by - ay * bx;
        if (Math.abs(determinant) < 1e-8f) return;

        float dx = b[j] - a[i];
        float dy = b[j + 1] - a[i + 1];
        float s = (dx * by - dy * bx) / determinant;
        float t = (dx * ay - dy * ax) / determinant;
        if (s < 0f || s > 1f || t < 0f || t > 1f) return;

        float depthA = a[i + 2] + (a[i + 5] - a[i + 2]) * s;
        float depthB = b[j + 2] + (b[j + 5] - b[j + 2]) * t;
        boolean firstIsLower = depthA < depthB;
        float delta = Math.abs(depthA - depthB);
        float distance = first.perspective ? delta / (depthA * depthB) : delta;
        float radiusSum = first.radius + second.radius;
        if (distance < radiusSum * 0.25f || distance > radiusSum * 4f) return;
        float strength = 0.34f * (1f - Math.max(0f, (distance / radiusSum - 1f) / 3f));
        float scale = first.perspective ? Math.max(depthA, depthB) : 1f;
        float width = Math.max(0.001f, focalLength * scale * radiusSum * 1.55f);
        // Offset slightly away from the upper-left light so the shadow remains visible at the lip.
        // At a self-crossing both runs share the same material. Restrict the spot to the far run.
        float depthLimit = first == second ? Math.min(depthA, depthB) + 0.68f * delta : Float.MAX_VALUE;
        pair.add(a[i] + ax * s + width * 0.22f, a[i + 1] + ay * s - width * 0.17f,
                width, strength, firstIsLower, depthLimit);
    }
}
