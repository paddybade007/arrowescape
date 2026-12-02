package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.Particle;
import com.paddy.ropeescape.physics.Vector3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class UntangleDetector {
    private static final float EPSILON = 1e-6f;
    private final Map<Rope, DragRoute> dragRoutes = new HashMap<>();
    private Anchor movingAnchor;

    private static final class DragRoute {
        final List<DragWrap> covers;
        final List<RopeFold> folds;

        DragRoute(List<DragWrap> covers, List<RopeFold> committed) {
            this.covers = covers;
            folds = new ArrayList<>(committed);
        }
    }

    private static final class DragWrap {
        RopeFold next;
        final Vector3 from;
        boolean repeat;

        DragWrap(RopeFold next, Vector3 from, boolean repeat) {
            this.next = next;
            this.from = new Vector3(from);
            this.repeat = repeat;
        }
    }

    Set<Rope> findTangledRopes(List<Rope> ropes) {
        Set<Rope> tangled = new HashSet<>();
        float[][] bounds = new float[ropes.size()][4];

        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            if (rope.isReleasing()) continue;

            for (RopeFold fold : rope.folds) {
                if (fold.isActive()) {
                    tangled.add(rope);
                    tangled.add(fold.cover);
                }
            }

            float[] extent = bounds[i];
            extent[0] = extent[2] = Float.POSITIVE_INFINITY;
            extent[1] = extent[3] = Float.NEGATIVE_INFINITY;
            for (Vector3 point : rope.getRenderPoints()) {
                extent[0] = Math.min(extent[0], point.x);
                extent[1] = Math.max(extent[1], point.x);
                extent[2] = Math.min(extent[2], point.y);
                extent[3] = Math.max(extent[3], point.y);
            }
        }

        for (int i = 0; i < ropes.size(); i++) {
            Rope first = ropes.get(i);
            if (first.isReleasing()) continue;
            float[] a = bounds[i];

            for (int j = i + 1; j < ropes.size(); j++) {
                Rope second = ropes.get(j);
                if (second.isReleasing() || (tangled.contains(first) && tangled.contains(second))) continue;
                float[] b = bounds[j];
                if (a[0] > b[1] || b[0] > a[1] || a[2] > b[3] || b[2] > a[3]) continue;

                if (renderedPathsCross(first, second)) {
                    tangled.add(first);
                    tangled.add(second);
                }
            }
        }
        return tangled;
    }

    private boolean renderedPathsCross(Rope first, Rope second) {
        Vector3[] a = first.getRenderPoints();
        Vector3[] b = second.getRenderPoints();
        if (a == null || b == null) return false;
        int lastA = a.length - 2;
        int lastB = b.length - 2;

        for (int i = 0; i <= lastA; i++) {
            for (int j = 0; j <= lastB; j++) {
                if (sharesJoint(first, second, i, j, lastA, lastB)) continue;
                if (segmentsCross(a[i], a[i + 1], b[j], b[j + 1], false)) return true;
            }
        }
        return findUnderCrossing(first, second, null);
    }

    private boolean sharesJoint(Rope first, Rope second, int i, int j, int lastA, int lastB) {
        return (i == 0 && j == 0 && first.startAnchor == second.startAnchor)
                || (i == 0 && j == lastB && first.startAnchor == second.endAnchor)
                || (i == lastA && j == 0 && first.endAnchor == second.startAnchor)
                || (i == lastA && j == lastB && first.endAnchor == second.endAnchor);
    }

    public boolean beginDrag(Anchor anchor, List<Rope> ropes) {
        dragRoutes.clear();
        movingAnchor = anchor;
        if (anchor == null) return false;

        int[] crossing = new int[2];
        for (Rope moving : ropes) {
            if (moving.isReleasing() || !moving.hasAnchor(anchor)) continue;
            Anchor opposite = moving.startAnchor == anchor ? moving.endAnchor : moving.startAnchor;

            List<DragWrap> covers = new ArrayList<>();
            for (Rope other : ropes) {
                if (other == moving || other.isReleasing() || other.hasAnchor(anchor)) continue;
                boolean belowMoving = false;
                for (RopeFold fold : other.folds) {
                    if (fold.cover == moving) belowMoving = true;
                }
                if (belowMoving) continue;

                RopeFold adjacentWrap = null;
                for (RopeFold fold : moving.folds) {
                    if (fold.cover != other) continue;
                    adjacentWrap = fold;
                    if (moving.startAnchor == anchor) break;
                }
                if (adjacentWrap != null) {
                    RopeFold next = adjacentWrap.nextWrap(moving.folds);
                    if (next != null) covers.add(new DragWrap(next, anchor.worldPos, true));
                } else if (findUnderCrossing(moving, other, crossing)) {
                    RopeFold next = new RopeFold(moving, other, opposite, crossing[0], crossing[1]);
                    covers.add(new DragWrap(next, anchor.worldPos, false));
                }
            }
            if (!covers.isEmpty()) {
                dragRoutes.put(moving, new DragRoute(covers, moving.folds));
            }
        }
        return !dragRoutes.isEmpty();
    }

    List<RopeFold> previewFolds(Rope moving, Vector3 start, Vector3 end) {
        DragRoute route = dragRoutes.get(moving);
        if (route == null) return new ArrayList<>(moving.folds);

        List<RopeFold> result = new ArrayList<>(route.folds);
        boolean fromStart = moving.startAnchor == movingAnchor;
        Vector3 target = fromStart ? start : end;
        for (DragWrap wrap : route.covers) {
            if (addsWrap(wrap, start, end, target)) {
                result.add(fromStart ? 0 : result.size(), wrap.next);
            }
        }
        return result;
    }

    boolean recordDragPosition() {
        if (movingAnchor == null) return false;

        boolean addedWrap = false;

        for (Map.Entry<Rope, DragRoute> entry : dragRoutes.entrySet()) {
            Rope moving = entry.getKey();
            DragRoute route = entry.getValue();
            boolean fromStart = moving.startAnchor == movingAnchor;
            Vector3 start = moving.startAnchor.worldPos;
            Vector3 end = moving.endAnchor.worldPos;
            for (DragWrap wrap : route.covers) {
                if (wrap.next != null && wrap.repeat && !wrap.next.isAwayFromCover(wrap.from)
                        && wrap.next.isAwayFromCover(movingAnchor.worldPos)) {
                    wrap.from.set(movingAnchor.worldPos);
                }
                if (!addsWrap(wrap, start, end, movingAnchor.worldPos)) continue;

                RopeFold added = wrap.next;
                added.lockDirection(moving);
                route.folds.add(fromStart ? 0 : route.folds.size(), added);
                addedWrap = true;
                wrap.from.set(movingAnchor.worldPos);
                wrap.repeat = true;
                wrap.next = added.nextWrap(route.folds);
            }
        }
        return addedWrap;
    }

    private boolean addsWrap(DragWrap wrap, Vector3 start, Vector3 end, Vector3 target) {
        RopeFold fold = wrap.next;
        if (fold == null || !fold.stillEngaged()) return false;

        return wrap.repeat ? fold.crossedToOtherSide(wrap.from, target)
                : wrap.from.distanceSquared(target) > EPSILON && !fold.crossesCover(start, end);
    }

    private boolean findUnderCrossing(Rope first, Rope second, int[] crossing) {
        List<Particle> a = first.physics.particles;
        List<Particle> b = second.physics.particles;
        int lastA = a.size() - 2;
        int lastB = b.size() - 2;

        for (int i = 0; i <= lastA; i++) {
            Vector3 a1 = a.get(i).pos;
            Vector3 a2 = a.get(i + 1).pos;

            for (int j = 0; j <= lastB; j++) {
                // The joint itself is not a crossing when ropes share an anchor.
                if (sharesJoint(first, second, i, j, lastA, lastB)) continue;

                if (segmentsCross(a1, a2, b.get(j).pos, b.get(j + 1).pos, true)) {
                    if (crossing != null) {
                        crossing[0] = i;
                        crossing[1] = j;
                    }
                    return true;
                }
            }
        }
        return false;
    }

    static boolean segmentsCross(Vector3 a1, Vector3 a2, Vector3 b1, Vector3 b2, boolean checkBelow) {
        if (Math.min(a1.x, a2.x) > Math.max(b1.x, b2.x)
                || Math.min(b1.x, b2.x) > Math.max(a1.x, a2.x)
                || Math.min(a1.y, a2.y) > Math.max(b1.y, b2.y)
                || Math.min(b1.y, b2.y) > Math.max(a1.y, a2.y)) {
            return false;
        }

        float ax = a2.x - a1.x;
        float ay = a2.y - a1.y;
        float bx = b2.x - b1.x;
        float by = b2.y - b1.y;
        float dx = b1.x - a1.x;
        float dy = b1.y - a1.y;
        float denominator = ax * by - ay * bx;
        if (Math.abs(denominator) < EPSILON) {
            if (Math.abs(dx * ay - dy * ax) >= EPSILON) return false;

            float aLengthSquared = ax * ax + ay * ay;
            if (aLengthSquared < EPSILON * EPSILON) return false;

            float from = (dx * ax + dy * ay) / aLengthSquared;
            float to = from + (bx * ax + by * ay) / aLengthSquared;
            float overlapStart = Math.max(0f, Math.min(from, to));
            float overlapEnd = Math.min(1f, Math.max(from, to));
            if (overlapEnd - overlapStart <= EPSILON) return false;
            if (!checkBelow) return true;

            return isBelow(a1, a2, b1, b2, overlapStart, (overlapStart - from) / (to - from))
                    || isBelow(a1, a2, b1, b2, overlapEnd, (overlapEnd - from) / (to - from));
        }

        float t = (dx * by - dy * bx) / denominator;
        float u = (dx * ay - dy * ax) / denominator;
        if (t < -EPSILON || t > 1f + EPSILON || u < -EPSILON || u > 1f + EPSILON) return false;
        return !checkBelow || isBelow(a1, a2, b1, b2, t, u);
    }

    private static boolean isBelow(Vector3 a1, Vector3 a2, Vector3 b1, Vector3 b2, float t, float u) {
        float movingHeight = a1.z + t * (a2.z - a1.z);
        float otherHeight = b1.z + u * (b2.z - b1.z);
        return movingHeight + EPSILON < otherHeight;
    }
}