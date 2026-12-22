package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.Vector3;

/** Fixed-time interpolation for seating a peg or easing it back after a rejected drop. */
final class AnchorSettle {
    private static final float SEAT_SECONDS = 0.13f;
    private static final float RETURN_SECONDS = 0.22f;

    private final Vector3 origin = new Vector3();
    final Vector3 position = new Vector3();
    BoardSlot slot;
    boolean accepted;
    private float elapsed;

    void start(Anchor anchor, BoardSlot target, boolean accepted) {
        origin.set(anchor.worldPos);
        position.set(origin);
        slot = target;
        this.accepted = accepted;
        elapsed = 0f;
    }

    boolean isRunning() {
        return slot != null;
    }

    boolean advance(float dt) {
        elapsed += dt;
        float t = Math.min(1f, elapsed / (accepted ? SEAT_SECONDS : RETURN_SECONDS));
        float eased = t * t * (3f - 2f * t);
        Vector3 target = slot.worldPos;
        position.set(origin.x + (target.x - origin.x) * eased,
                origin.y + (target.y - origin.y) * eased,
                origin.z + (target.z - origin.z) * eased);
        return t >= 1f;
    }

    void clear() {
        slot = null;
    }
}
