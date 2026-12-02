package com.paddy.ropeescape.physics;

public class Particle {
    public final Vector3 pos = new Vector3();
    public final Vector3 prevPos = new Vector3();
    public final Vector3 velocity = new Vector3();
    public float invMass = 1.0f;
    public boolean pinned = false;

    public Particle(float x, float y, float z, float invMass) {
        this.pos.set(x, y, z);
        this.prevPos.set(x, y, z);
        this.invMass = invMass;
        this.pinned = (invMass <= 0.0001f);
    }

    public void setPosition(float x, float y, float z) {
        this.pos.set(x, y, z);
        this.prevPos.set(x, y, z);
        this.velocity.set(0, 0, 0);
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