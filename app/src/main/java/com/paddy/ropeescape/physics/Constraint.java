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

        float delta = (dist - restLength) / dist;
        float correctionAmount = delta * stiffness;

        float corrX = dx * correctionAmount;
        float corrY = dy * correctionAmount;
        float corrZ = dz * correctionAmount;

        if (!p1.pinned) {
            float factor = w1 / wSum;
            p1.pos.x += corrX * factor;
            p1.pos.y += corrY * factor;
            p1.pos.z += corrZ * factor;
        }

        if (!p2.pinned) {
            float factor = w2 / wSum;
            p2.pos.x -= corrX * factor;
            p2.pos.y -= corrY * factor;
            p2.pos.z -= corrZ * factor;
        }
    }

    private void solveBending() {
        if (p1 == null || p3 == null) return;
        float w1 = p1.pinned ? 0f : p1.invMass;
        float w3 = p3.pinned ? 0f : p3.invMass;
        float wSum = w1 + w3;
        if (wSum <= 1e-6f) return;

        float dx = p3.pos.x - p1.pos.x;
        float dy = p3.pos.y - p1.pos.y;
        float dz = p3.pos.z - p1.pos.z;
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist < 1e-6f) return;

        float delta = (dist - restLength) / dist;
        float correctionAmount = delta * (stiffness * 0.5f);

        float corrX = dx * correctionAmount;
        float corrY = dy * correctionAmount;
        float corrZ = dz * correctionAmount;

        if (!p1.pinned) {
            float factor = w1 / wSum;
            p1.pos.x += corrX * factor;
            p1.pos.y += corrY * factor;
            p1.pos.z += corrZ * factor;
        }

        if (!p3.pinned) {
            float factor = w3 / wSum;
            p3.pos.x -= corrX * factor;
            p3.pos.y -= corrY * factor;
            p3.pos.z -= corrZ * factor;
        }
    }
}