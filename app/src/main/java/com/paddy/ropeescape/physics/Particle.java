package com.paddy.ropeescape.physics;

public class Particle {
    public final Vector3 pos = new Vector3();
    public final Vector3 prevPos = new Vector3();
    public final Vector3 velocity = new Vector3();
    // World position before this input increment or simulation step. Unlike prevPos,
    // this remains fixed while corrections change the Verlet velocity.
    final Vector3 contactOrigin = new Vector3();
    public float invMass = 1.0f;
    public boolean pinned = false;

    public Particle(float x, float y, float z, float invMass) {
        setPosition(x, y, z);
        this.invMass = invMass;
        this.pinned = (invMass <= 0.0001f);
    }

    public void setPosition(float x, float y, float z) {
        this.pos.set(x, y, z);
        this.prevPos.set(x, y, z);
        contactOrigin.set(pos);
        this.velocity.set(0, 0, 0);
    }

    // Leave just a fraction of the constraint displacement as elastic recoil.
    void project(float dx, float dy, float dz) {
        pos.add(dx, dy, dz);
        prevPos.add(0.72f * dx, 0.72f * dy, 0.72f * dz);
    }

    public void updateVerlet(float dt, float damping, Vector3 gravity) {
        if (pinned || invMass <= 0.0001f) {
            velocity.set(0, 0, 0);
            return;
        }

        // Verlet integration: newPos = pos + (pos - prevPos)*damping + accel*dt^2
        float vx = (pos.x - prevPos.x) * damping + gravity.x * dt * dt;
        float vy = (pos.y - prevPos.y) * damping + gravity.y * dt * dt;
        float vz = (pos.z - prevPos.z) * damping + gravity.z * dt * dt;

        prevPos.set(pos);
        pos.add(vx, vy, vz);
        velocity.set(vx / dt, vy / dt, vz / dt);
    }

    public void pinTo(Vector3 target) {
        this.pos.set(target);
        this.prevPos.set(target);
        this.velocity.set(0, 0, 0);
    }
}