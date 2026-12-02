package com.paddy.ropeescape.physics;

import java.util.ArrayList;
import java.util.List;

public class RopePhysics {
    public String id;
    public String startAnchorId;
    public String endAnchorId;
    public int colorHex;
    public float ropeRadius = 0.08f;

    public final List<Particle> particles = new ArrayList<>();
    public final List<Constraint> distanceConstraints = new ArrayList<>();
    public final List<Constraint> bendingConstraints = new ArrayList<>();

    public Vector3[] splinePoints;
    public int splinePointCount = 72;
    private static final int SAMPLES_PER_BEND = 4;
    private Vector3[] foldPath = new Vector3[0];
    private float[] foldDistances = new float[0];
    private final List<FoldGuide> appliedFolds = new ArrayList<>();
    private float[] foldSpans = new float[0];

    public static final class FoldGuide {
        final RopePhysics cover;
        final boolean startOver;
        final Vector3[] controls;

        public FoldGuide(RopePhysics cover, boolean startOver, Vector3[] controls) {
            this.cover = cover;
            this.startOver = startOver;
            this.controls = controls;
        }
    }

    public RopePhysics(String id, String startAnchorId, String endAnchorId, int colorHex,
                       Vector3 startPos, Vector3 endPos, int numParticles, float initialZOffset) {
        this.id = id;
        this.startAnchorId = startAnchorId;
        this.endAnchorId = endAnchorId;
        this.colorHex = colorHex;

        // Create particles evenly distributed between startPos and endPos with Z arching offset
        for (int i = 0; i < numParticles; i++) {
            float t = (float) i / (float) (numParticles - 1);
            Vector3 pos = Vector3.lerp(startPos, endPos, t);
            // Arch Z slightly so over-under layer is preserved
            float archZ = (float) Math.sin(t * Math.PI) * 0.05f + initialZOffset;
            pos.z += archZ;

            float invMass = (i == 0 || i == numParticles - 1) ? 0.0f : 1.0f;
            Particle p = new Particle(pos.x, pos.y, pos.z, invMass);
            particles.add(p);
        }

        // Distance constraints
        for (int i = 0; i < numParticles - 1; i++) {
            Particle p1 = particles.get(i);
            Particle p2 = particles.get(i + 1);
            distanceConstraints.add(new Constraint(p1, p2, 0.98f));
        }

        // Bending constraints across 3 particles
        for (int i = 0; i < numParticles - 2; i++) {
            Particle p1 = particles.get(i);
            Particle p2 = particles.get(i + 1);
            Particle p3 = particles.get(i + 2);
            bendingConstraints.add(new Constraint(p1, p2, p3, 0.45f));
        }

        this.splinePointCount = Math.max(48, numParticles * 2);
        this.splinePoints = new Vector3[splinePointCount];
        for (int i = 0; i < splinePointCount; i++) {
            splinePoints[i] = new Vector3();
        }
    }

    public Particle getStartParticle() {
        return particles.get(0);
    }

    public Particle getEndParticle() {
        return particles.get(particles.size() - 1);
    }

    public void setEndpoints(Vector3 start, Vector3 end) {
        Particle startParticle = getStartParticle();
        Particle endParticle = getEndParticle();
        Vector3 oldStart = startParticle.pos;
        Vector3 oldEnd = endParticle.pos;
        int segmentCount = particles.size() - 1;

        // Leave enough length for a shallow arch when ropes cross.
        float clearance = 2f * ropeRadius;
        float length = (float) Math.sqrt(start.distanceSquared(end) + clearance * clearance);
        float segmentLength = length / segmentCount;
        for (Constraint constraint : distanceConstraints) {
            constraint.restLength = segmentLength;
        }
        for (Constraint constraint : bendingConstraints) {
            constraint.restLength = 2f * segmentLength;
        }

        if (start.x != oldStart.x || start.y != oldStart.y || end.x != oldEnd.x || end.y != oldEnd.y) {
            float oldLength = (float) Math.sqrt(oldStart.distanceSquared(oldEnd) + clearance * clearance);
            float shapeScale = Math.min(1f, length / oldLength);

            // Move the interior with the anchors and shrink excess lateral slack.
            // Keep height and Verlet history so collisions can preserve over/under layering.
            for (int i = 1; i < segmentCount; i++) {
                float t = (float) i / segmentCount;
                float oldX = oldStart.x + t * (oldEnd.x - oldStart.x);
                float oldY = oldStart.y + t * (oldEnd.y - oldStart.y);
                float x = start.x + t * (end.x - start.x);
                float y = start.y + t * (end.y - start.y);
                Particle particle = particles.get(i);
                particle.pos.x = x + (particle.pos.x - oldX) * shapeScale;
                particle.pos.y = y + (particle.pos.y - oldY) * shapeScale;
                particle.prevPos.x = x + (particle.prevPos.x - oldX) * shapeScale;
                particle.prevPos.y = y + (particle.prevPos.y - oldY) * shapeScale;
            }
        }

        startParticle.pinTo(start);
        endParticle.pinTo(end);
    }

    public float foldedLength(Vector3 start, Vector3 end, List<FoldGuide> folds) {
        int pointCount = buildFoldPath(start, end, folds);
        return foldDistances[pointCount - 1];
    }

    public void setFolds(List<FoldGuide> folds) {
        if (folds.isEmpty()) {
            clearFold();
            return;
        }

        appliedFolds.clear();
        appliedFolds.addAll(folds);
        int pointCount = buildFoldPath(getStartParticle().pos, getEndParticle().pos, folds);
        float spacing = foldDistances[pointCount - 1] / (particles.size() - 1);

        int spanSize = folds.size() * 3;
        if (foldSpans.length < spanSize) foldSpans = new float[spanSize];
        int base = 1;
        for (int i = 0; i < folds.size(); i++) {
            int samples = folds.get(i).controls.length * SAMPLES_PER_BEND;
            int midpoint = base + samples / 2;
            foldSpans[i * 3] = foldDistances[base] / spacing;
            foldSpans[i * 3 + 1] = (foldDistances[midpoint - 1] + foldDistances[midpoint]) * 0.5f / spacing;
            foldSpans[i * 3 + 2] = foldDistances[base + samples - 1] / spacing;
            base += samples;
        }

        int segment = 0;
        for (int i = 1; i < particles.size() - 1; i++) {
            float distance = i * spacing;
            while (segment < pointCount - 2 && foldDistances[segment + 1] < distance) segment++;

            Particle particle = particles.get(i);
            sampleFoldSegment(segment, distance, particle.pos);
            particle.prevPos.set(particle.pos);
            particle.velocity.set(0f, 0f, 0f);
            particle.pinned = true;
        }
    }

    private void sampleFoldSegment(int segment, float distance, Vector3 output) {
        Vector3 from = foldPath[segment];
        Vector3 to = foldPath[segment + 1];
        float length = foldDistances[segment + 1] - foldDistances[segment];
        float t = length > 0f ? (distance - foldDistances[segment]) / length : 0f;
        output.set(from.x + t * (to.x - from.x), from.y + t * (to.y - from.y),
                from.z + t * (to.z - from.z));
    }

    float foldOrderAt(RopePhysics other, int segment, float fraction) {
        float index = segment + fraction;
        for (int i = 0; i < appliedFolds.size(); i++) {
            FoldGuide fold = appliedFolds.get(i);
            int span = i * 3;
            if (fold.cover == other && index >= foldSpans[span] - 0.5f
                    && index <= foldSpans[span + 2] + 0.5f) {
                return fold.startOver == (index < foldSpans[span + 1]) ? 1f : -1f;
            }
        }
        return 0f;
    }

    private int buildFoldPath(Vector3 start, Vector3 end, List<FoldGuide> folds) {
        int pointCount = foldPointCount(folds);
        if (foldPath.length < pointCount) {
            foldPath = new Vector3[pointCount];
            for (int i = 0; i < pointCount; i++) foldPath[i] = new Vector3();
            foldDistances = new float[pointCount];
        }

        foldPath[0].set(start);
        int offset = 1;
        Vector3 prev = start;
        for (int i = 0; i < folds.size(); i++) {
            Vector3[] controls = folds.get(i).controls;
            Vector3 following = i + 1 < folds.size() ? folds.get(i + 1).controls[0] : end;
            for (int j = 0; j < controls.length; j++) {
                Vector3 next = j + 1 < controls.length ? controls[j + 1] : following;
                roundFoldBend(prev, controls[j], next, offset);
                offset += SAMPLES_PER_BEND;
                prev = controls[j];
            }
        }
        foldPath[offset].set(end);
        for (int i = 1; i < pointCount; i++) {
            foldDistances[i] = foldDistances[i - 1] + foldPath[i - 1].distance(foldPath[i]);
        }
        return pointCount;
    }

    private static int foldPointCount(List<FoldGuide> folds) {
        int count = 2;
        for (FoldGuide fold : folds) count += fold.controls.length * SAMPLES_PER_BEND;
        return count;
    }

    private void roundFoldBend(Vector3 prev, Vector3 corner, Vector3 next, int offset) {
        float incoming = corner.distance(prev);
        float outgoing = corner.distance(next);
        float trimLimit = 2.5f * ropeRadius;
        Vector3 before = Vector3.lerp(corner, prev, Math.min(0.48f, trimLimit / Math.max(1e-6f, incoming)));
        Vector3 after = Vector3.lerp(corner, next, Math.min(0.48f, trimLimit / Math.max(1e-6f, outgoing)));
        for (int i = 0; i < SAMPLES_PER_BEND; i++) {
            float t = (float) i / (SAMPLES_PER_BEND - 1);
            float a = (1f - t) * (1f - t);
            float b = 2f * t * (1f - t);
            float c = t * t;
            foldPath[offset + i].set(a * before.x + b * corner.x + c * after.x,
                    a * before.y + b * corner.y + c * after.y,
                    a * before.z + b * corner.z + c * after.z);
        }
    }

    private void clearFold() {
        if (appliedFolds.isEmpty()) return;
        appliedFolds.clear();
        for (int i = 1; i < particles.size() - 1; i++) {
            Particle particle = particles.get(i);
            particle.pinned = false;
            particle.prevPos.set(particle.pos);
        }
    }

    public void updateConstraints() {
        if (!appliedFolds.isEmpty()) return;

        // Forward distance constraint pass
        int numDist = distanceConstraints.size();
        for (int i = 0; i < numDist; i++) {
            distanceConstraints.get(i).solve();
        }

        // Backward distance constraint pass to rapidly propagate endpoint movement
        for (int i = numDist - 1; i >= 0; i--) {
            distanceConstraints.get(i).solve();
        }

        // Bending constraint pass
        int numBend = bendingConstraints.size();
        for (int i = 0; i < numBend; i++) {
            bendingConstraints.get(i).solve();
        }

        // Hard distance clamp: guarantees no segment ever stretches past restLength * 1.15
        enforceMaxSegmentLength();
    }

    private void enforceMaxSegmentLength() {
        int numDist = distanceConstraints.size();
        for (int i = 0; i < numDist; i++) {
            Constraint c = distanceConstraints.get(i);
            Particle p1 = c.p1;
            Particle p2 = c.p2;

            float maxAllowed = c.restLength * 1.15f;
            float dx = p2.pos.x - p1.pos.x;
            float dy = p2.pos.y - p1.pos.y;
            float dz = p2.pos.z - p1.pos.z;
            float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

            if (dist > maxAllowed && dist > 1e-6f) {
                float scale = maxAllowed / dist;
                float cx = dx * (1.0f - scale);
                float cy = dy * (1.0f - scale);
                float cz = dz * (1.0f - scale);

                float w1 = p1.pinned ? 0f : p1.invMass;
                float w2 = p2.pinned ? 0f : p2.invMass;
                float wSum = w1 + w2;
                if (wSum <= 1e-6f) continue;

                if (!p1.pinned) {
                    float factor = w1 / wSum;
                    p1.pos.x += cx * factor;
                    p1.pos.y += cy * factor;
                    p1.pos.z += cz * factor;
                }
                if (!p2.pinned) {
                    float factor = w2 / wSum;
                    p2.pos.x -= cx * factor;
                    p2.pos.y -= cy * factor;
                    p2.pos.z -= cz * factor;
                }
            }
        }
    }

    public void updateVerlet(float dt, float damping, Vector3 gravity) {
        for (Particle p : particles) {
            p.updateVerlet(dt, damping, gravity);
        }
    }

    /**
     * Computes Catmull-Rom spline points uniformly for smooth, unbreakable 3D rope rendering.
     */
    public void generateSplinePoints() {
        if (!appliedFolds.isEmpty()) {
            int lastPoint = foldPointCount(appliedFolds) - 1;
            float spacing = foldDistances[lastPoint] / (splinePointCount - 1);
            int segment = 0;
            for (int i = 0; i < splinePointCount; i++) {
                float distance = i * spacing;
                while (segment < lastPoint - 1 && foldDistances[segment + 1] < distance) segment++;
                sampleFoldSegment(segment, distance, splinePoints[i]);
            }
            return;
        }

        int n = particles.size();
        if (n < 2) return;

        for (int i = 0; i < splinePointCount; i++) {
            float u = (float) i / (float) (splinePointCount - 1); // 0.0 to 1.0
            float globalSeg = u * (n - 1);
            int segIndex = Math.min((int) globalSeg, n - 2);
            float t = globalSeg - segIndex;

            Vector3 p0 = particles.get(Math.max(0, segIndex - 1)).pos;
            Vector3 p1 = particles.get(segIndex).pos;
            Vector3 p2 = particles.get(segIndex + 1).pos;
            Vector3 p3 = particles.get(Math.min(n - 1, segIndex + 2)).pos;

            catmullRom(p0, p1, p2, p3, t, splinePoints[i]);
        }
    }

    private void catmullRom(Vector3 p0, Vector3 p1, Vector3 p2, Vector3 p3, float t, Vector3 out) {
        float t2 = t * t;
        float t3 = t2 * t;

        out.x = 0.5f * ((2f * p1.x) + (-p0.x + p2.x) * t + (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 + (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3);
        out.y = 0.5f * ((2f * p1.y) + (-p0.y + p2.y) * t + (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 + (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3);
        out.z = 0.5f * ((2f * p1.z) + (-p0.z + p2.z) * t + (2f * p0.z - 5f * p1.z + 4f * p2.z - p3.z) * t2 + (-p0.z + 3f * p1.z - 3f * p2.z + p3.z) * t3);
    }
}