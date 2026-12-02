package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.Particle;
import com.paddy.ropeescape.physics.RopePhysics;
import com.paddy.ropeescape.physics.Vector3;

import java.util.List;

final class RopeFold {
    final Rope cover;
    private final Vector3 firstBend;
    private final Vector3 secondBend;
    private final float tangentX;
    private final float tangentY;
    private final float acrossX;
    private final float acrossY;
    private final float crossingX;
    private final float crossingY;
    private final boolean startOver;
    private final float clearance;
    private final float axisHeight;
    private final float entryOffset;
    private final float laneSpacing;
    private Boolean startNearFirst;

    RopeFold(Rope moving, Rope cover, Anchor opposite, int movingSegment, int coverSegment) {
        this.cover = cover;
        startOver = moving.startAnchor != opposite;
        Vector3 a = moving.physics.particles.get(movingSegment).pos;
        Vector3 b = moving.physics.particles.get(movingSegment + 1).pos;
        Vector3 c = cover.physics.particles.get(coverSegment).pos;
        Vector3 d = cover.physics.particles.get(coverSegment + 1).pos;
        float dx = d.x - c.x;
        float dy = d.y - c.y;
        float length = (float) Math.hypot(dx, dy);
        tangentX = dx / length;
        tangentY = dy / length;

        float ax = b.x - a.x;
        float ay = b.y - a.y;
        float determinant = ax * dy - ay * dx;
        float t = Math.abs(determinant) > 1e-6f
                ? ((c.x - a.x) * ay - (c.y - a.y) * ax) / determinant : 0.5f;
        t = Math.max(0f, Math.min(1f, t));
        float x = c.x + dx * t;
        float y = c.y + dy * t;
        crossingX = x;
        crossingY = y;

        float normalX = -tangentY;
        float normalY = tangentX;
        Vector3 fixedEnd = opposite.worldPos;
        float side = (fixedEnd.x - x) * normalX + (fixedEnd.y - y) * normalY;
        clearance = moving.physics.ropeRadius + cover.physics.ropeRadius;
        axisHeight = Math.max(c.z + (d.z - c.z) * t,
                moving.physics.ropeRadius * 0.52f + clearance * 0.84f);
        float depth = 1.05f * clearance;
        float direction = side >= 0f ? -1f : 1f;
        float signedDepth = direction * depth;
        acrossX = normalX * direction;
        acrossY = normalY * direction;
        float width = moving.physics.ropeRadius * 1.45f;
        entryOffset = depth + clearance * 0.52f;
        laneSpacing = moving.physics.ropeRadius * 2.05f;
        float bendX = x + normalX * signedDepth;
        float bendY = y + normalY * signedDepth;
        float height = moving.physics.ropeRadius * 0.5f;
        firstBend = new Vector3(bendX - tangentX * width, bendY - tangentY * width, height);
        secondBend = new Vector3(bendX + tangentX * width, bendY + tangentY * width, height);
    }

    private RopeFold(RopeFold base, float offset) {
        cover = base.cover;
        tangentX = base.tangentX;
        tangentY = base.tangentY;
        acrossX = base.acrossX;
        acrossY = base.acrossY;
        clearance = base.clearance;
        axisHeight = base.axisHeight;
        entryOffset = base.entryOffset;
        laneSpacing = base.laneSpacing;
        startOver = base.startOver;
        float dx = tangentX * offset;
        float dy = tangentY * offset;
        crossingX = base.crossingX + dx;
        crossingY = base.crossingY + dy;
        firstBend = new Vector3(base.firstBend).add(dx, dy, 0f);
        secondBend = new Vector3(base.secondBend).add(dx, dy, 0f);
    }

    RopeFold nextWrap(List<RopeFold> route) {
        float min = 0f;
        float max = 0f;
        for (Particle particle : cover.physics.particles) {
            float along = (particle.pos.x - crossingX) * tangentX + (particle.pos.y - crossingY) * tangentY;
            min = Math.min(min, along);
            max = Math.max(max, along);
        }

        float direction = max >= -min ? 1f : -1f;
        for (int lane = 1; lane <= route.size() + 1; lane++) {
            float offset = laneSpacing * lane * direction;
            if (canUseLane(offset, min, max, route)) return new RopeFold(this, offset);
            if (canUseLane(-offset, min, max, route)) return new RopeFold(this, -offset);
        }
        return null;
    }

    private boolean canUseLane(float offset, float min, float max, List<RopeFold> route) {
        if (offset < min || offset > max) return false;

        float x = crossingX + tangentX * offset;
        float y = crossingY + tangentY * offset;
        for (RopeFold fold : route) {
            if (fold.cover != cover) continue;
            float dx = fold.crossingX - x;
            float dy = fold.crossingY - y;
            if (dx * dx + dy * dy < laneSpacing * laneSpacing * 0.8f) return false;
        }
        return true;
    }

    boolean isActive() {
        return !cover.isReleasing();
    }

    boolean crossesCover(Vector3 start, Vector3 end) {
        for (int i = 1; i < cover.physics.particles.size(); i++) {
            Particle first = cover.physics.particles.get(i - 1);
            Particle second = cover.physics.particles.get(i);
            if (UntangleDetector.segmentsCross(start, end, first.pos, second.pos, false)) return true;
        }
        return false;
    }

    boolean isAwayFromCover(Vector3 point) {
        float margin = cover.physics.ropeRadius * 0.35f;
        List<Particle> particles = cover.physics.particles;
        for (int i = 1; i < particles.size(); i++) {
            Vector3 a = particles.get(i - 1).pos;
            Vector3 b = particles.get(i).pos;
            float dx = b.x - a.x;
            float dy = b.y - a.y;
            float lengthSquared = dx * dx + dy * dy;
            if (lengthSquared <= 1e-8f) continue;

            float t = ((point.x - a.x) * dx + (point.y - a.y) * dy) / lengthSquared;
            t = Math.max(0f, Math.min(1f, t));
            float x = point.x - (a.x + dx * t);
            float y = point.y - (a.y + dy * t);
            if (x * x + y * y <= margin * margin) return false;
        }
        return true;
    }

    boolean crossedToOtherSide(Vector3 start, Vector3 end) {
        float margin = cover.physics.ropeRadius * 0.35f;
        List<Particle> particles = cover.physics.particles;
        for (int i = 1; i < particles.size(); i++) {
            Vector3 a = particles.get(i - 1).pos;
            Vector3 b = particles.get(i).pos;
            if (!UntangleDetector.segmentsCross(start, end, a, b, false)) continue;

            float dx = b.x - a.x;
            float dy = b.y - a.y;
            float threshold = margin * (float) Math.hypot(dx, dy);
            float from = dx * (start.y - a.y) - dy * (start.x - a.x);
            float to = dx * (end.y - a.y) - dy * (end.x - a.x);
            if ((from < -threshold && to > threshold) || (from > threshold && to < -threshold)) {
                return true;
            }
        }
        return false;
    }

    boolean stillEngaged() {
        return isActive() && (crossesCover(entryFor(firstBend), firstBend)
                || crossesCover(firstBend, secondBend)
                || crossesCover(secondBend, entryFor(secondBend)));
    }

    static void addGuides(List<RopeFold> folds, Vector3 start, Vector3 end,
                          List<RopePhysics.FoldGuide> output) {
        for (int first = 0; first < folds.size();) {
            RopeFold pattern = folds.get(first);
            int next = first + 1;
            while (next < folds.size() && folds.get(next).cover == pattern.cover) next++;

            float center = 0f;
            for (int i = first; i < next; i++) {
                RopeFold fold = folds.get(i);
                center += pattern.alongCover(fold.crossingX, fold.crossingY);
            }
            int turns = next - first;
            center /= turns;
            RopeFold last = folds.get(next - 1);
            float lastOffset = pattern.alongCover(last.crossingX, last.crossingY);
            boolean forward = Math.abs(lastOffset) >= 0.25f * pattern.laneSpacing
                    ? lastOffset >= 0f
                    : pattern.startNearFirst != null ? pattern.startNearFirst
                    : pattern.startsNearFirstBend(start, end);

            float lower = Float.POSITIVE_INFINITY;
            float upper = Float.NEGATIVE_INFINITY;
            for (Particle particle : pattern.cover.physics.particles) {
                float distance = pattern.alongCover(particle.pos.x, particle.pos.y);
                lower = Math.min(lower, distance);
                upper = Math.max(upper, distance);
            }

            float padding = Math.min(pattern.clearance * 0.22f, (upper - lower) * 0.12f);
            lower += padding;
            upper -= padding;
            float pitch = Math.min(pattern.laneSpacing * 1.08f, (upper - lower) / turns);
            float halfSpan = pitch * turns * 0.5f;
            center = Math.max(lower + halfSpan, Math.min(upper - halfSpan, center));
            float direction = forward ? 1f : -1f;
            for (int i = 0; i < turns; i++) {
                float entry = center + direction * (i * pitch - halfSpan);
                output.add(pattern.createTurn(entry, pitch * direction));
            }
            first = next;
        }
    }

    private RopePhysics.FoldGuide createTurn(float entry, float signedPitch) {
        Vector3[] points = new Vector3[13];
        float radius = clearance * 0.92f;
        float verticalRadius = clearance * 0.84f;
        for (int i = 0; i < points.length; i++) {
            float progress = i / (float) (points.length - 1);
            float distance = entry + signedPitch * progress;
            Vector3 axis = coverPointAt(distance);
            float phase = (float) (2.0 * Math.PI * progress);
            float side = -radius * (float) Math.cos(phase);
            float height = verticalRadius * (float) Math.sin(phase) * (startOver ? 1f : -1f);
            axis.x += acrossX * side;
            axis.y += acrossY * side;
            axis.z = axisHeight + height;
            points[i] = axis;
        }
        return new RopePhysics.FoldGuide(cover.physics, startOver, points);
    }

    private Vector3 coverPointAt(float distance) {
        List<Particle> particles = cover.physics.particles;
        Vector3 nearest = particles.get(0).pos;
        float best = Float.POSITIVE_INFINITY;
        for (int i = 1; i < particles.size(); i++) {
            Vector3 a = particles.get(i - 1).pos;
            Vector3 b = particles.get(i).pos;
            float from = alongCover(a.x, a.y);
            float to = alongCover(b.x, b.y);
            float gap = Math.abs(from - distance);
            if (gap < best) {
                best = gap;
                nearest = a;
            }
            if ((distance - from) * (distance - to) <= 0f && Math.abs(to - from) > 1e-6f) {
                return Vector3.lerp(a, b, (distance - from) / (to - from));
            }
        }
        Vector3 last = particles.get(particles.size() - 1).pos;
        return new Vector3(Math.abs(alongCover(last.x, last.y) - distance) < best ? last : nearest);
    }

    private float alongCover(float x, float y) {
        return (x - crossingX) * tangentX + (y - crossingY) * tangentY;
    }

    void lockDirection(Rope moving) {
        if (startNearFirst == null) {
            startNearFirst = startsNearFirstBend(moving.startAnchor.worldPos, moving.endAnchor.worldPos);
        }
    }

    private Vector3 entryFor(Vector3 bend) {
        return new Vector3(bend).add(-acrossX * entryOffset, -acrossY * entryOffset, 0f);
    }

    void bendCoverForRendering() {
        Vector3[] spline = cover.physics.splinePoints;
        float radius = cover.physics.ropeRadius;
        float reach = 5f * radius;
        for (int i = 1; i < spline.length - 1; i++) {
            Vector3 point = spline[i];
            float dx = point.x - crossingX;
            float dy = point.y - crossingY;
            float window = 1f - (dx * dx + dy * dy) / (reach * reach);
            if (window <= 0f) continue;

            float along = (dx * tangentX + dy * tangentY) / reach;
            float endpointWeight = Math.min(1f, Math.min(i, spline.length - 1 - i) / 6f);
            float shift = 0.95f * radius * window * window * (0.4f + 1.6f * along) * endpointWeight;
            point.x += acrossX * shift * 0.40f;
            point.y += acrossY * shift * 0.40f;
            float falloff = window * window * endpointWeight;
            point.z += (axisHeight - point.z) * falloff;
        }
    }

    private boolean startsNearFirstBend(Vector3 start, Vector3 end) {
        return (end.x - start.x) * tangentX + (end.y - start.y) * tangentY >= 0f;
    }
}
