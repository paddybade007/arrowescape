package com.paddy.ropeescape.physics;

public class Constraint {
    public enum Type {
        DISTANCE,
        BENDING,
        PIN
    }

    public Type type;
    public Particle p1;
    public Particle p2;
    public Particle p3; // Used for bending constraints (p1 - p2 - p3)
    public float restLength;
    public float stiffness;

    public Constraint(Particle p1, Particle p2, float stiffness) {
        this.type = Type.DISTANCE;
        this.p1 = p1;
        this.p2 = p2;
        this.restLength = p1.pos.distance(p2.pos);
        this.stiffness = stiffness;
    }

    public Constraint(Particle p1, Particle p2, Particle p3, float stiffness) {
        this.type = Type.BENDING;
        this.p1 = p1;
        this.p2 = p2;
        this.p3 = p3;
        this.restLength = p1.pos.distance(p3.pos); // Bending distance between endpoints p1 & p3
        this.stiffness = stiffness;
    }

    public void solve() {
        if (type == Type.DISTANCE) {
            solveDistance();
        } else if (type == Type.BENDING) {
            solveBending();
        }
    }

    private void solveDistance() {
        if (p1 == null || p2 == null) return;
        float w1 = p1.pinned ? 0f : p1.invMass;
        float w2 = p2.pinned ? 0f : p2.invMass;
        float wSum = w1 + w2;
        if (wSum <= 1e-6f) return;

        float dx = p2.pos.x - p1.pos.x;
        float dy = p2.pos.y - p1.pos.y;
        float dz = p2.pos.z - p1.pos.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-6f) return;

        // A cord transmits tension readily. Pushing its ends together should let
        // neighboring sections slide closer instead of buckling into little loops.
        float response = dist > restLength * 1.10f ? 1f : dist > restLength ? stiffness : 0.24f;
        float correction = (dist - restLength) * response / (dist * wSum);
        float x = dx * correction, y = dy * correction, z = dz * correction;
        if (w1 > 0f) p1.project(x * w1, y * w1, z * w1);
        if (w2 > 0f) p2.project(-x * w2, -y * w2, -z * w2);
    }

    private void solveBending() {
        if (p2.pinned) return;
        // Distribute curvature over several links. A shallow arc only needs a
        // little smoothing, while a sharp turn should relax much more quickly.
        float dx = (p1.pos.x + p3.pos.x) * 0.5f - p2.pos.x;
        float dy = (p1.pos.y + p3.pos.y) * 0.5f - p2.pos.y;
        float dz = (p1.pos.z + p3.pos.z) * 0.5f - p2.pos.z;
        float offsetSq = dx * dx + dy * dy + dz * dz;
        float bend = Math.min(1f, offsetSq / Math.max(1e-10f, 0.012f * restLength * restLength));
        float response = stiffness * (0.35f + 0.65f * bend);
        p2.project(dx * response, dy * response, dz * response);
    }
}