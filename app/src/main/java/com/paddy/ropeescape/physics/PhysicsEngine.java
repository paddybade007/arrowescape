package com.paddy.ropeescape.physics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PhysicsEngine {
    private final List<RopePhysics> ropes = new ArrayList<>();
    private final List<Bounds> collisionBounds = new ArrayList<>();
    private final float[] contact = new float[2];
    public final Vector3 gravity = new Vector3(0f, 0f, -0.25f);
    public float damping = 0.965f;
    public int solverIterations = 20;
    private final Map<RopePhysics, Map<RopePhysics, CrossingOrder>> crossingOrders = new HashMap<>();
    private int frame;
    private String liftedAnchorId;

    private static final class Bounds {
        float minX;
        float maxX;
        float minY;
        float maxY;

        void set(RopePhysics rope) {
            minX = minY = Float.POSITIVE_INFINITY;
            maxX = maxY = Float.NEGATIVE_INFINITY;
            for (Particle particle : rope.particles) {
                Vector3 position = particle.pos;
                minX = Math.min(minX, position.x);
                maxX = Math.max(maxX, position.x);
                minY = Math.min(minY, position.y);
                maxY = Math.max(maxY, position.y);
            }
        }

        boolean overlaps(Bounds other, float padding) {
            return minX <= other.maxX + padding && other.minX <= maxX + padding
                    && minY <= other.maxY + padding && other.minY <= maxY + padding;
        }
    }

    private static class CrossingOrder {
        final float firstAbove;
        int lastSeenFrame;

        CrossingOrder(float firstAbove) {
            this.firstAbove = firstAbove;
        }
    }

    public void addRope(RopePhysics rope) {
        ropes.add(rope);
        crossingOrders.put(rope, new HashMap<>());
    }

    public void removeRope(RopePhysics rope) {
        ropes.remove(rope);
        crossingOrders.remove(rope);
        for (Map<RopePhysics, CrossingOrder> orders : crossingOrders.values()) {
            orders.remove(rope);
        }
    }

    public boolean hasRopes() {
        return !ropes.isEmpty();
    }

    public void setLiftedAnchor(String anchorId) {
        liftedAnchorId = anchorId;
    }

    public void clear() {
        ropes.clear();
        crossingOrders.clear();
        liftedAnchorId = null;
        frame = 0;
    }

    public void step(float dt) {
        frame++;
        float subDt = dt / (float) solverIterations;

        for (int step = 0; step < solverIterations; step++) {
            // 1. Verlet Integration
            for (RopePhysics rope : ropes) {
                rope.updateVerlet(subDt, damping, gravity);
            }

            // 2. Solve rope internal constraints (distance & bending with forward/backward passes & hard max distance clamp)
            for (RopePhysics rope : ropes) {
                rope.updateConstraints();
            }

            // 3. Solve Rope-to-Rope 3D Segment Capsule Collisions
            solveRopeCollisions();

            // 4. Solve Board Plane Collision (Z >= 0)
            solveBoardCollisions();
        }

        // 5. Generate smooth spline points for rendering
        for (RopePhysics rope : ropes) {
            rope.generateSplinePoints();
        }
    }

    private void solveRopeCollisions() {
        for (int i = 0; i < ropes.size(); i++) {
            if (i == collisionBounds.size()) collisionBounds.add(new Bounds());
            collisionBounds.get(i).set(ropes.get(i));
        }

        for (int i = 0; i < ropes.size(); i++) {
            RopePhysics first = ropes.get(i);
            List<Particle> a = first.particles;
            Map<RopePhysics, CrossingOrder> orders = Objects.requireNonNull(crossingOrders.get(first));

            for (int j = i + 1; j < ropes.size(); j++) {
                RopePhysics second = ropes.get(j);
                List<Particle> b = second.particles;
                float clearance = first.ropeRadius + second.ropeRadius;
                // Leave headroom for earlier pairs to move particles during this solver pass.
                if (!collisionBounds.get(i).overlaps(collisionBounds.get(j), clearance * 1.5f)) continue;

                CrossingOrder order = orders.get(second);
                // Allow brief contact gaps while the solver moves the crossing between segments.
                if (order != null && frame - order.lastSeenFrame > 2) order = null;

                for (int ai = 0; ai < a.size() - 1; ai++) {
                    Particle a1 = a.get(ai);
                    Particle a2 = a.get(ai + 1);
                    for (int bi = 0; bi < b.size() - 1; bi++) {
                        Particle b1 = b.get(bi);
                        Particle b2 = b.get(bi + 1);
                        if (!boundsOverlap(a1.pos, a2.pos, b1.pos, b2.pos, clearance)) continue;

                        boolean crosses = intersectXY(a1.pos, a2.pos, b1.pos, b2.pos, contact);
                        float distanceSquared = crosses ? 0f
                                : Vector3.segmentSegmentDistanceSquared(a1.pos, a2.pos, b1.pos, b2.pos, contact);
                        if (distanceSquared >= clearance * clearance) continue;

                        float s = contact[0];
                        float t = contact[1];
                        float wA1 = a1.pinned ? 0f : a1.invMass * (1f - s);
                        float wA2 = a2.pinned ? 0f : a2.invMass * s;
                        float wB1 = b1.pinned ? 0f : b1.invMass * (1f - t);
                        float wB2 = b2.pinned ? 0f : b2.invMass * t;
                        float effectiveWeight = (1f - s) * wA1 + s * wA2 + (1f - t) * wB1 + t * wB2;
                        if (effectiveWeight <= 1e-6f) continue;

                        float dz = interpolate(a1.pos.z, a2.pos.z, s) - interpolate(b1.pos.z, b2.pos.z, t);
                        // A fold passes under on one leg and over on the return leg.
                        float foldOrder = first.foldOrderAt(second, ai, s);
                        if (foldOrder == 0f) foldOrder = -second.foldOrderAt(first, bi, t);
                        float nx = 0f;
                        float ny = 0f;
                        float nz;
                        float correction;
                        if (crosses) {
                            if (order == null) {
                                float sign = chooseUpperRope(first, second, dz);
                                order = new CrossingOrder(sign);
                                orders.put(second, order);
                            }
                            order.lastSeenFrame = frame;
                            nz = foldOrder != 0f ? foldOrder : order.firstAbove;
                            correction = clearance - dz * nz;
                        } else {
                            float distance = (float) Math.sqrt(distanceSquared);
                            if (distance <= 1e-4f) continue;

                            nx = (interpolate(a1.pos.x, a2.pos.x, s) - interpolate(b1.pos.x, b2.pos.x, t)) / distance;
                            ny = (interpolate(a1.pos.y, a2.pos.y, s) - interpolate(b1.pos.y, b2.pos.y, t)) / distance;
                            nz = dz / distance;
                            if (Math.abs(nz) < 0.15f) {
                                float sign = order != null ? order.firstAbove : (dz >= 0f ? 1f : -1f);
                                nz = (foldOrder != 0f ? foldOrder : sign) * 0.3f;
                            }
                            correction = clearance - distance;
                        }
                        if (correction <= 0f) continue;

                        // Bound the response near pinned ends, where effective weight can be tiny.
                        float totalWeight = wA1 + wA2 + wB1 + wB2;
                        float push = correction * 0.5f / Math.max(effectiveWeight, totalWeight * 0.5f);
                        a1.pos.add(nx * push * wA1, ny * push * wA1, nz * push * wA1);
                        a2.pos.add(nx * push * wA2, ny * push * wA2, nz * push * wA2);
                        b1.pos.add(-nx * push * wB1, -ny * push * wB1, -nz * push * wB1);
                        b2.pos.add(-nx * push * wB2, -ny * push * wB2, -nz * push * wB2);
                    }
                }
            }
        }
    }

    private float chooseUpperRope(RopePhysics first, RopePhysics second, float heightDifference) {
        boolean liftFirst = first.startAnchorId.equals(liftedAnchorId) || first.endAnchorId.equals(liftedAnchorId);
        boolean liftSecond = second.startAnchorId.equals(liftedAnchorId) || second.endAnchorId.equals(liftedAnchorId);
        if (liftFirst != liftSecond) return liftFirst ? 1f : -1f;
        return heightDifference >= 0f ? 1f : -1f;
    }

    private static boolean boundsOverlap(Vector3 a, Vector3 b, Vector3 c, Vector3 d, float padding) {
        return Math.min(a.x, b.x) <= Math.max(c.x, d.x) + padding
                && Math.min(c.x, d.x) <= Math.max(a.x, b.x) + padding
                && Math.min(a.y, b.y) <= Math.max(c.y, d.y) + padding
                && Math.min(c.y, d.y) <= Math.max(a.y, b.y) + padding;
    }

    private static boolean intersectXY(Vector3 a, Vector3 b, Vector3 c, Vector3 d, float[] contact) {
        float ax = b.x - a.x;
        float ay = b.y - a.y;
        float bx = d.x - c.x;
        float by = d.y - c.y;
        float determinant = ax * by - ay * bx;
        if (Math.abs(determinant) <= 1e-7f) return false;

        float dx = c.x - a.x;
        float dy = c.y - a.y;
        float s = (dx * by - dy * bx) / determinant;
        float t = (dx * ay - dy * ax) / determinant;
        if (s < 0f || s > 1f || t < 0f || t > 1f) return false;

        contact[0] = s;
        contact[1] = t;
        return true;
    }

    private static float interpolate(float start, float end, float fraction) {
        return start + (end - start) * fraction;
    }

    private void solveBoardCollisions() {
        for (RopePhysics rope : ropes) {
            float minZ = rope.ropeRadius * 0.5f;
            for (Particle p : rope.particles) {
                if (!p.pinned && p.pos.z < minZ) {
                    p.pos.z = minZ;
                    // Friction on board plane
                    p.prevPos.x = p.pos.x - (p.pos.x - p.prevPos.x) * 0.85f;
                    p.prevPos.y = p.pos.y - (p.pos.y - p.prevPos.y) * 0.85f;
                }
            }
        }
    }
}