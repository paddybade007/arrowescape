package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.RopePhysics;
import com.paddy.ropeescape.physics.Vector3;

public class Rope {
    private static final int REQUIRED_CLEAR_FRAMES = 20;
    private static final float RELEASE_SECONDS = 0.42f;
    public String id;
    public Anchor startAnchor;
    public Anchor endAnchor;
    public RopePhysics physics;
    public int colorHex;
    private final float[] rgba = new float[4];
    private int clearFrames;
    private float releaseProgress;
    private boolean retractFromStart;
    private Vector3[] releasePoints;
    private long releaseRevision;

    public Rope(String id, Anchor startAnchor, Anchor endAnchor, RopePhysics physics, int colorHex) {
        this.id = id;
        this.startAnchor = startAnchor;
        this.endAnchor = endAnchor;
        this.physics = physics;
        this.colorHex = colorHex;

        Anchor.unpackColor(colorHex, rgba);
    }

    MoveState saveMoveState() {
        return new MoveState(this);
    }

    static final class MoveState {
        final Rope rope;
        private final Vector3[] particlePositions;
        private final Vector3[] previousPositions;
        private final Vector3[] spline;
        private final Vector3[] releasePoints;
        private final int clearFrames;
        private final float releaseProgress;
        private final boolean retractFromStart;

        MoveState(Rope rope) {
            this.rope = rope;
            int count = rope.physics.particles.size();
            particlePositions = new Vector3[count];
            previousPositions = new Vector3[count];
            for (int i = 0; i < count; i++) {
                particlePositions[i] = new Vector3(rope.physics.particles.get(i).pos);
                previousPositions[i] = new Vector3(rope.physics.particles.get(i).prevPos);
            }
            spline = copyPoints(rope.physics.splinePoints);
            releasePoints = copyPoints(rope.releasePoints);
            clearFrames = rope.clearFrames;
            releaseProgress = rope.releaseProgress;
            retractFromStart = rope.retractFromStart;
        }

        void restore() {
            for (int i = 0; i < particlePositions.length; i++) {
                rope.physics.particles.get(i).pos.set(particlePositions[i]);
                rope.physics.particles.get(i).prevPos.set(previousPositions[i]);
            }
            rope.physics.refreshRestSpacing();
            for (int i = 0; i < spline.length; i++) {
                rope.physics.splinePoints[i].set(spline[i]);
            }
            rope.physics.markSplineChanged();
            rope.releasePoints = releasePoints;
            rope.releaseRevision++;
            rope.clearFrames = clearFrames;
            rope.releaseProgress = releaseProgress;
            rope.retractFromStart = retractFromStart;
        }

        private static Vector3[] copyPoints(Vector3[] points) {
            if (points == null) return null;
            Vector3[] copy = new Vector3[points.length];
            for (int i = 0; i < points.length; i++) copy[i] = new Vector3(points[i]);
            return copy;
        }
    }

    public boolean hasAnchor(Anchor anchor) {
        return startAnchor == anchor || endAnchor == anchor;
    }

    public boolean observeCrossing(boolean crossed) {
        clearFrames = crossed ? 0 : clearFrames + 1;
        return clearFrames >= REQUIRED_CLEAR_FRAMES;
    }

    public boolean isReleasing() {
        return releasePoints != null;
    }

    public void startRelease(Anchor movedAnchor) {
        releaseRevision++;
        retractFromStart = endAnchor.isFixed() || (!startAnchor.isFixed() && movedAnchor == startAnchor);
        Vector3[] spline = physics.splinePoints;
        releasePoints = new Vector3[spline.length];
        for (int i = 0; i < spline.length; i++) {
            releasePoints[i] = new Vector3(spline[i]);
        }
    }

    public boolean advanceRelease(float dt) {
        releaseProgress = Math.min(1f, releaseProgress + dt / RELEASE_SECONDS);
        if (releaseProgress >= 1f) return true;
        releaseRevision++;

        float eased = releaseProgress * releaseProgress * (3f - 2f * releaseProgress);
        float remaining = 1f - eased;
        Vector3[] spline = physics.splinePoints;
        int last = spline.length - 1;
        float startIndex = retractFromStart ? eased * last : 0f;
        for (int i = 0; i <= last; i++) {
            float index = startIndex + i * remaining;
            int segment = Math.min((int) index, last - 1);
            float t = index - segment;
            Vector3 from = spline[segment];
            Vector3 to = spline[segment + 1];
            releasePoints[i].set(
                    from.x + (to.x - from.x) * t,
                    from.y + (to.y - from.y) * t,
                    from.z + (to.z - from.z) * t);
        }
        return false;
    }

    public long getRenderRevision() {
        return isReleasing() ? Long.MIN_VALUE + releaseRevision
                : physics.getSplineVersion();
    }

    public Vector3[] getRenderPoints() {
        return isReleasing() ? releasePoints : physics.splinePoints;
    }

    public Vector3 getReleaseAnchorPosition(Anchor anchor) {
        Anchor movingAnchor = retractFromStart ? startAnchor : endAnchor;
        if (anchor != movingAnchor) return anchor.worldPos;
        return releasePoints[retractFromStart ? 0 : releasePoints.length - 1];
    }

    public float getReleaseScale() {
        return Math.min(1f, (1f - releaseProgress) / 0.25f);
    }

    public float[] getColorRGBA() {
        return rgba;
    }
}