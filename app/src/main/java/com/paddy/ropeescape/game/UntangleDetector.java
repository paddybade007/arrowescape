package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.Particle;
import com.paddy.ropeescape.physics.Vector3;

import java.util.ArrayList;
import java.util.List;

public class UntangleDetector {
    private static final float EPSILON = 1e-6f;
    private final List<Rope> tangled = new ArrayList<>();
    private float[][] bounds = new float[0][4];

    List<Rope> findTangledRopes(List<Rope> ropes) {
        tangled.clear();
        if (bounds.length < ropes.size()) bounds = new float[ropes.size()][4];

        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            if (rope.isReleasing()) continue;

            float[] extent = bounds[i];
            extent[0] = extent[2] = Float.POSITIVE_INFINITY;
            extent[1] = extent[3] = Float.NEGATIVE_INFINITY;
            for (Vector3 point : rope.physics.splinePoints) {
                extent[0] = Math.min(extent[0], point.x);
                extent[1] = Math.max(extent[1], point.x);
                extent[2] = Math.min(extent[2], point.y);
                extent[3] = Math.max(extent[3], point.y);
            }
            if (physicalPathsCross(rope, rope)) markTangled(rope);
        }

        for (int i = 0; i < ropes.size(); i++) {
            Rope first = ropes.get(i);
            if (first.isReleasing()) continue;
            float[] a = bounds[i];

            for (int j = i + 1; j < ropes.size(); j++) {
                Rope second = ropes.get(j);
                if (second.isReleasing()) continue;
                if (tangled.contains(first) && tangled.contains(second)) continue;
                if (touchesPeg(first, second.startAnchor) || touchesPeg(first, second.endAnchor)
                        || touchesPeg(second, first.startAnchor) || touchesPeg(second, first.endAnchor)) {
                    markTangled(first);
                    markTangled(second);
                    continue;
                }
                float[] b = bounds[j];
                if (a[0] > b[1] || b[0] > a[1] || a[2] > b[3] || b[2] > a[3]) continue;

                if (physicalPathsCross(first, second)) {
                    markTangled(first);
                    markTangled(second);
                }
            }
        }
        return tangled;
    }

    private void markTangled(Rope rope) {
        if (!tangled.contains(rope)) tangled.add(rope);
    }

    /** Peg contact blocks release only when the cord's centerline enters the peg footprint. */
    private boolean touchesPeg(Rope rope, Anchor peg) {
        if (peg == null || rope.hasAnchor(peg)) return false;
        float radius = peg.pegRadius();
        float centerZ = peg.worldPos.z + radius * 0.20f;
        float halfHeight = radius * 0.38f + rope.physics.ropeRadius;
        float bottom = centerZ - halfHeight;
        float top = centerZ + halfHeight;
        Vector3[] path = rope.physics.splinePoints;
        for (int i = 1; i < path.length; i++) {
            Vector3 a = path[i - 1];
            Vector3 b = path[i];
            if (Math.max(a.z, b.z) < bottom || Math.min(a.z, b.z) > top) continue;

            float from = 0f;
            float to = 1f;
            float dz = b.z - a.z;
            if (dz != 0f) {
                float first = (bottom - a.z) / dz;
                float last = (top - a.z) / dz;
                from = Math.max(0f, Math.min(first, last));
                to = Math.min(1f, Math.max(first, last));
            }

            float x = a.x - peg.worldPos.x;
            float y = a.y - peg.worldPos.y;
            float dx = b.x - a.x;
            float dy = b.y - a.y;
            float lengthSquared = dx * dx + dy * dy;
            float t = lengthSquared > EPSILON
                    ? Math.max(from, Math.min(to, -(x * dx + y * dy) / lengthSquared))
                    : from;
            x += dx * t;
            y += dy * t;
            // At the rim, half the cord is outside. Only a strict overlap blocks release.
            if (x * x + y * y < radius * radius) return true;
        }
        return false;
    }

    private boolean physicalPathsCross(Rope first, Rope second) {
        // Use the same curved centerlines as the tube mesh. Each simulated link
        // contains two rendered segments, so reject their combined bounds first.
        Vector3[] a = first.physics.splinePoints;
        Vector3[] b = second.physics.splinePoints;
        boolean self = first == second;
        int gap = self ? first.physics.selfContactGap() : 0;
        for (int i = 0; i + 2 < a.length; i += 2) {
            Vector3 p = a[i], mid = a[i + 1], q = a[i + 2];
            float minX = Math.min(mid.x, Math.min(p.x, q.x));
            float maxX = Math.max(mid.x, Math.max(p.x, q.x));
            float minY = Math.min(mid.y, Math.min(p.y, q.y));
            float maxY = Math.max(mid.y, Math.max(p.y, q.y));
            for (int j = self ? i + 2 * gap : 0; j + 2 < b.length; j += 2) {
                Vector3 u = b[j], center = b[j + 1], v = b[j + 2];
                if (minX > Math.max(center.x, Math.max(u.x, v.x))
                        || maxX < Math.min(center.x, Math.min(u.x, v.x))
                        || minY > Math.max(center.y, Math.max(u.y, v.y))
                        || maxY < Math.min(center.y, Math.min(u.y, v.y))) continue;
                for (int m = i; m <= i + 1; m++) {
                    for (int n = j; n <= j + 1; n++) {
                        if (!self && sharesJoint(first, second, m, n, a.length - 2, b.length - 2)) continue;
                        if (segmentsCross(a[m], a[m + 1], b[n], b[n + 1], false)) return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean sharesJoint(Rope first, Rope second, int i, int j, int lastA, int lastB) {
        return (i == 0 && j == 0 && first.startAnchor == second.startAnchor)
                || (i == 0 && j == lastB && first.startAnchor == second.endAnchor)
                || (i == lastA && j == 0 && first.endAnchor == second.startAnchor)
                || (i == lastA && j == lastB && first.endAnchor == second.endAnchor);
    }

    /** Keep a peg seated only when a live rope crosses its actual lifting footprint. */
    boolean isAnchorCovered(Anchor anchor, List<Rope> ropes) {
        float x = anchor.worldPos.x;
        float y = anchor.worldPos.y;
        for (int i = 0; i < ropes.size(); i++) {
            Rope rope = ropes.get(i);
            if (rope.isReleasing() || rope.hasAnchor(anchor)) continue;
            float reach = anchor.pegRadius() + rope.physics.ropeRadius;
            float minimumZ = anchor.worldPos.z + rope.physics.ropeRadius;
            List<Particle> particles = rope.physics.particles;
            for (int j = 1; j < particles.size(); j++) {
                Vector3 a = particles.get(j - 1).pos;
                Vector3 b = particles.get(j).pos;
                if (Math.max(a.z, b.z) < minimumZ) continue;
                float dx = b.x - a.x;
                float dy = b.y - a.y;
                float lengthSquared = dx * dx + dy * dy;
                float t = lengthSquared > EPSILON
                        ? Math.max(0f, Math.min(1f, ((x - a.x) * dx + (y - a.y) * dy) / lengthSquared))
                        : 0f;
                float gapX = x - a.x - t * dx;
                float gapY = y - a.y - t * dy;
                if (gapX * gapX + gapY * gapY < reach * reach && a.z + t * (b.z - a.z) >= minimumZ) {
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