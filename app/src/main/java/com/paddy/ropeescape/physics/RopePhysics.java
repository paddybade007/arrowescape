package com.paddy.ropeescape.physics;

import java.util.ArrayList;
import java.util.List;

public class RopePhysics {
    public String id;
    public String startAnchorId;
    public String endAnchorId;
    public int colorHex;
    public float ropeRadius = 0.08f;
    public float startPegRadius;
    public float endPegRadius;

    public final List<Particle> particles = new ArrayList<>();
    public final List<Constraint> distanceConstraints = new ArrayList<>();
    public final List<Constraint> bendingConstraints = new ArrayList<>();

    public Vector3[] splinePoints;
    public final int splinePointCount;
    private long splineVersion;
    private float restSpacing = Float.NaN;
    static final float SPLINE_CLEARANCE = 0.12f;
    private static final float MAX_SLACK_RATIO = 0.012f;
    private float firstContact;
    private float lastContact;

    public RopePhysics(String id, String startAnchorId, String endAnchorId, int colorHex,
                       Vector3 startPos, Vector3 endPos, int numParticles, float initialZOffset) {
        this.id = id;
        this.startAnchorId = startAnchorId;
        this.endAnchorId = endAnchorId;
        this.colorHex = colorHex;

        // The initial layer only seeds the crossing order. Both ends start seated.
        firstContact = numParticles - 1;
        for (int i = 0; i < numParticles; i++) {
            float t = (float) i / (float) (numParticles - 1);
            Vector3 pos = Vector3.lerp(startPos, endPos, t);
            float ramp = Math.min(1f, 6f * Math.min(t, 1f - t));
            pos.z += ramp * initialZOffset;

            float invMass = (i == 0 || i == numParticles - 1) ? 0.0f : 1.0f;
            Particle p = new Particle(pos.x, pos.y, pos.z, invMass);
            particles.add(p);
        }

        // Distance constraints
        for (int i = 0; i < numParticles - 1; i++) {
            Particle p1 = particles.get(i);
            Particle p2 = particles.get(i + 1);
            distanceConstraints.add(new Constraint(p1, p2, 0.90f));
        }

        // Bending constraints across 3 particles
        for (int i = 0; i < numParticles - 2; i++) {
            Particle p1 = particles.get(i);
            Particle p2 = particles.get(i + 1);
            Particle p3 = particles.get(i + 2);
            bendingConstraints.add(new Constraint(p1, p2, p3, 0.40f));
        }

        // Include every simulated particle, with one interpolated point between neighbors.
        this.splinePointCount = 2 * numParticles - 1;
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

        if (start.distanceSquared(oldStart) > 0f || end.distanceSquared(oldEnd) > 0f) {
            // Transfer most motion to the free span up to the first live contact.
            // The far side is pulled by the distance constraints as the contact slips.
            for (int i = 1; i < segmentCount; i++) {
                Particle particle = particles.get(i);
                if (particle.pinned) continue;
                float fromStart = gripInfluence(i, firstContact, segmentCount);
                float fromEnd = gripInfluence(segmentCount - i, segmentCount - lastContact, segmentCount);
                float dx = fromStart * (start.x - oldStart.x) + fromEnd * (end.x - oldEnd.x);
                float dy = fromStart * (start.y - oldStart.y) + fromEnd * (end.y - oldEnd.y);
                float dz = fromStart * fromStart * (start.z - oldStart.z)
                        + fromEnd * fromEnd * (end.z - oldEnd.z);
                particle.pos.add(dx, dy, dz);
                particle.prevPos.add(dx, dy, dz);
            }
            startParticle.pinTo(start);
            endParticle.pinTo(end);
        }
        refreshRestSpacing();
    }

    private static float gripInfluence(int index, float freeSpan, int segments) {
        float local = Math.max(0f, 1f - index / Math.max(1f, freeSpan));
        float along = 1f - (float) index / segments;
        return 0.78f * local * local + 0.22f * along;
    }

    void beginContactScan() {
        firstContact = particles.size() - 1;
        lastContact = 0f;
    }

    void touchAt(float index) {
        firstContact = Math.min(firstContact, index);
        lastContact = Math.max(lastContact, index);
    }

    private float straightLength(Vector3 start, Vector3 end) {
        float chord = start.distance(end);
        float crossingSpace = 2f * ropeRadius;
        float slack = Math.min(chord * MAX_SLACK_RATIO, ropeRadius * 0.35f);
        return (float) Math.sqrt(chord * chord + crossingSpace * crossingSpace) + slack;
    }

    public void refreshRestSpacing() {
        // Let a trapped cord take the longer route around another strand. Keep
        // a small tensile bias so surplus length retracts once the contact clears.
        float relaxed = straightLength(getStartParticle().pos, getEndParticle().pos);
        float arc = 0f;
        for (int i = 1; i < particles.size(); i++) {
            arc += particles.get(i - 1).pos.distance(particles.get(i).pos);
        }
        setRestSpacing(Math.max(relaxed, arc * 0.96f) / (particles.size() - 1));
    }

    /** Neighboring links form one continuous tube, even around a curve. */
    public int selfContactGap() {
        float clearance = 2f * ropeRadius * (1f + SPLINE_CLEARANCE);
        float spacing = Math.max(0.001f, distanceConstraints.get(0).restLength);
        return Math.max(4, 2 + (int) Math.ceil(clearance / spacing));
    }

    float floorZ() {
        return PhysicsEngine.BOARD_SURFACE_Z + ropeRadius;
    }

    private void setRestSpacing(float spacing) {
        if (restSpacing == spacing) return;
        restSpacing = spacing;
        for (int i = 0; i < distanceConstraints.size(); i++) distanceConstraints.get(i).restLength = spacing;
        for (int i = 0; i < bendingConstraints.size(); i++) bendingConstraints.get(i).restLength = 2f * spacing;
    }

    public void updateConstraints() {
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
    }

    public void updateVerlet(float dt, float damping, Vector3 gravity) {
        for (int i = 0; i < particles.size(); i++) {
            particles.get(i).updateVerlet(dt, damping, gravity);
        }
    }

    public long getSplineVersion() {
        return splineVersion;
    }

    public void markSplineChanged() {
        splineVersion++;
    }

    /** Retain exact particle centers, with one bounded Catmull-Rom midpoint per segment. */
    public void generateSplinePoints() {
        int count = particles.size();
        if (count < 2) return;
        if (splineVersion != 0L) {
            boolean changed = false;
            for (int i = 0; i < count; i++) {
                Vector3 cached = splinePoints[2 * i];
                Vector3 position = particles.get(i).pos;
                if (cached.x != position.x || cached.y != position.y || cached.z != position.z) {
                    changed = true;
                    break;
                }
            }
            if (!changed) return;
        }

        float maxOffset = ropeRadius * SPLINE_CLEARANCE;
        float floor = floorZ();
        float maxOffsetSquared = maxOffset * maxOffset;
        for (int i = 0; i + 1 < count; i++) {
            Vector3 p0 = particles.get(Math.max(0, i - 1)).pos;
            Vector3 p1 = particles.get(i).pos;
            Vector3 p2 = particles.get(i + 1).pos;
            Vector3 p3 = particles.get(Math.min(count - 1, i + 2)).pos;
            splinePoints[2 * i].set(p1);

            float x = (p1.x + p2.x) * 0.5f;
            float y = (p1.y + p2.y) * 0.5f;
            float z = (p1.z + p2.z) * 0.5f;
            float dx = (p1.x + p2.x - p0.x - p3.x) * 0.0625f;
            float dy = (p1.y + p2.y - p0.y - p3.y) * 0.0625f;
            float dz = (p1.z + p2.z - p0.z - p3.z) * 0.0625f;
            float offsetSquared = dx * dx + dy * dy + dz * dz;
            float scale = offsetSquared > maxOffsetSquared ? maxOffset / (float) Math.sqrt(offsetSquared) : 1f;
            float height = z + dz * scale;
            if (p1.z >= floor && p2.z >= floor) height = Math.max(floor, height);
            splinePoints[2 * i + 1].set(x + dx * scale, y + dy * scale, height);
        }
        splinePoints[2 * count - 2].set(particles.get(count - 1).pos);
        markSplineChanged();
    }
}