package com.paddy.ropeescape.physics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PhysicsEngine {
    public static final float BOARD_SURFACE_Z = -0.025f;
    private final List<RopePhysics> ropes = new ArrayList<>();
    private static final int SEGMENTS_PER_BLOCK = 6;
    private final List<CollisionBounds> collisionBounds = new ArrayList<>();
    private final float[] contact = new float[2];
    public final Vector3 gravity = new Vector3(0f, 0f, -3.8f);
    public float damping = 0.84f;
    public int solverIterations = 8;
    private final Map<RopePhysics, Map<RopePhysics, List<CrossingOrder>>> crossingOrders = new HashMap<>();
    private int frame;
    private int contactPass;
    private String liftedAnchorId;

    private static final class Bounds {
        float minX;
        float maxX;
        float minY;
        float maxY;
        boolean valid;

        void set(List<Particle> particles, int first, int last) {
            Vector3 start = particles.get(first).pos;
            minX = maxX = start.x;
            minY = maxY = start.y;
            for (int i = first + 1; i <= last; i++) {
                Vector3 position = particles.get(i).pos;
                minX = Math.min(minX, position.x);
                maxX = Math.max(maxX, position.x);
                minY = Math.min(minY, position.y);
                maxY = Math.max(maxY, position.y);
            }
            valid = true;
        }

        boolean overlaps(Bounds other, float padding) {
            return minX <= other.maxX + padding && other.minX <= maxX + padding
                    && minY <= other.maxY + padding && other.minY <= maxY + padding;
        }

        boolean overlaps(Vector3 a, Vector3 b, float padding) {
            return minX <= Math.max(a.x, b.x) + padding && Math.min(a.x, b.x) <= maxX + padding
                    && minY <= Math.max(a.y, b.y) + padding && Math.min(a.y, b.y) <= maxY + padding;
        }
    }

    private static final class CollisionBounds {
        final List<Particle> particles;
        final Bounds wholeRope = new Bounds();
        final Bounds[] blocks;
        final int segmentCount;

        CollisionBounds(RopePhysics rope) {
            particles = rope.particles;
            segmentCount = particles.size() - 1;
            blocks = new Bounds[(segmentCount + SEGMENTS_PER_BLOCK - 1) / SEGMENTS_PER_BLOCK];
            for (int i = 0; i < blocks.length; i++) blocks[i] = new Bounds();
        }

        void beginPass() {
            wholeRope.valid = false;
            for (Bounds block : blocks) block.valid = false;
        }

        Bounds getWholeRope() {
            if (!wholeRope.valid) wholeRope.set(particles, 0, segmentCount);
            return wholeRope;
        }

        int endOfBlock(int block) {
            return Math.min(segmentCount, (block + 1) * SEGMENTS_PER_BLOCK);
        }

        Bounds getBlock(int block) {
            Bounds bounds = blocks[block];
            if (!bounds.valid) bounds.set(particles, block * SEGMENTS_PER_BLOCK, endOfBlock(block));
            return bounds;
        }

        void segmentChanged(int segment) {
            wholeRope.valid = false;
            // Both endpoint particles may have changed, including those shared by adjacent blocks.
            int first = Math.max(0, segment - 1) / SEGMENTS_PER_BLOCK;
            int last = Math.min(segmentCount - 1, segment + 1) / SEGMENTS_PER_BLOCK;
            for (int i = first; i <= last; i++) blocks[i].valid = false;
        }
    }

    private static class CrossingOrder {
        final float firstAbove;
        final boolean positiveTurn;
        int lastSeenFrame;
        int matchedPass;
        float segmentA;
        float segmentB;

        CrossingOrder(float firstAbove, boolean positiveTurn) {
            this.firstAbove = firstAbove;
            this.positiveTurn = positiveTurn;
        }
    }

    public void addRope(RopePhysics rope) {
        rope.beginContactScan();
        for (Particle particle : rope.particles) particle.contactOrigin.set(particle.pos);
        ropes.add(rope);
        collisionBounds.add(new CollisionBounds(rope));
        crossingOrders.put(rope, new HashMap<>());
    }

    public void removeRope(RopePhysics rope) {
        int index = ropes.indexOf(rope);
        if (index < 0) return;
        ropes.remove(index);
        collisionBounds.remove(index);
        crossingOrders.remove(rope);
        for (Map<RopePhysics, List<CrossingOrder>> orders : crossingOrders.values()) {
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
        collisionBounds.clear();
        crossingOrders.clear();
        liftedAnchorId = null;
        frame = 0;
        contactPass = 0;
    }

    public void step(float dt) {
        if (!(dt > 0f) || !Float.isFinite(dt)) return;
        frame++;
        for (Map<RopePhysics, List<CrossingOrder>> pairs : crossingOrders.values()) {
            for (List<CrossingOrder> contacts : pairs.values()) {
                for (int i = contacts.size() - 1; i >= 0; i--) {
                    if (frame - contacts.get(i).lastSeenFrame > 2) contacts.remove(i);
                }
            }
        }

        // Integrate once per fixed frame. The remaining passes project the ropes onto
        // their length and contact constraints without multiplying the frame damping.
        for (int i = 0; i < ropes.size(); i++) {
            ropes.get(i).updateVerlet(dt, damping, gravity);
        }

        for (int step = 0; step < solverIterations; step++) {
            for (int i = 0; i < ropes.size(); i++) {
                ropes.get(i).updateConstraints();
            }

            solveBoardCollisions();
            solveRopeCollisions(null);
            solveBoardCollisions();
        }

        finishMotion();
        updateSplines();
    }

    public void updateSplines() {
        for (int i = 0; i < ropes.size(); i++) {
            ropes.get(i).generateSplinePoints();
        }
    }

    private void solveRopeCollisions(String movingAnchorId) {
        contactPass++;
        for (int i = 0; i < collisionBounds.size(); i++) {
            collisionBounds.get(i).beginPass();
            RopePhysics rope = ropes.get(i);
            if (movesWith(rope, movingAnchorId)) rope.beginContactScan();
        }

        for (int i = 0; i < ropes.size(); i++) {
            RopePhysics first = ropes.get(i);
            List<Particle> a = first.particles;
            CollisionBounds firstBounds = collisionBounds.get(i);
            Map<RopePhysics, List<CrossingOrder>> orders = Objects.requireNonNull(crossingOrders.get(first));
            boolean firstMoves = movesWith(first, movingAnchorId);
            if (firstMoves) solveSelfContacts(first, firstBounds);

            for (int j = i + 1; j < ropes.size(); j++) {
                RopePhysics second = ropes.get(j);
                if (!firstMoves && !movesWith(second, movingAnchorId)) continue;
                List<Particle> b = second.particles;
                CollisionBounds secondBounds = collisionBounds.get(j);
                float pegReach = Math.max(Math.max(first.startPegRadius, first.endPegRadius)
                        + contactClearance(second.ropeRadius), Math.max(second.startPegRadius, second.endPegRadius)
                        + contactClearance(first.ropeRadius));
                float clearance = contactClearance(first.ropeRadius + second.ropeRadius);
                if (!firstBounds.getWholeRope().overlaps(secondBounds.getWholeRope(),
                        Math.max(pegReach, clearance))) continue;
                solvePeg(first, firstBounds, second.startAnchorId, second.getStartParticle().pos, second.startPegRadius);
                solvePeg(first, firstBounds, second.endAnchorId, second.getEndParticle().pos, second.endPegRadius);
                solvePeg(second, secondBounds, first.startAnchorId, first.getStartParticle().pos, first.startPegRadius);
                solvePeg(second, secondBounds, first.endAnchorId, first.getEndParticle().pos, first.endPegRadius);
                float firstFloor = first.floorZ();
                float secondFloor = second.floorZ();
                if (!firstBounds.getWholeRope().overlaps(secondBounds.getWholeRope(), clearance)) continue;

                List<CrossingOrder> ordersForPair = orders.get(second);

                for (int ai = 0; ai < a.size() - 1; ai++) {
                    Particle a1 = a.get(ai);
                    Particle a2 = a.get(ai + 1);
                    for (int block = 0; block < secondBounds.blocks.length; block++) {
                        if (!secondBounds.getBlock(block).overlaps(a1.pos, a2.pos, clearance)) continue;
                        int last = secondBounds.endOfBlock(block);
                        for (int bi = block * SEGMENTS_PER_BLOCK; bi < last; bi++) {
                            Particle b1 = b.get(bi);
                            Particle b2 = b.get(bi + 1);
                            if (!boundsOverlap(a1.pos, a2.pos, b1.pos, b2.pos, clearance)) continue;

                            float orderSign = 0f;
                            if (intersectXY(a1.pos, a2.pos, b1.pos, b2.pos, contact)) {
                                float u = contact[0], v = contact[1];
                                if (ordersForPair == null) {
                                    ordersForPair = new ArrayList<>();
                                    orders.put(second, ordersForPair);
                                }
                                float dz = interpolate(a1.pos.z, a2.pos.z, u) - interpolate(b1.pos.z, b2.pos.z, v);
                                // The two sides of a wrap cross in opposite directions.
                                // Never let the returning side inherit the outgoing layer.
                                boolean positiveTurn = (a2.pos.x - a1.pos.x) * (b2.pos.y - b1.pos.y)
                                        > (a2.pos.y - a1.pos.y) * (b2.pos.x - b1.pos.x);
                                CrossingOrder order = crossingAt(ordersForPair, ai + u, bi + v,
                                        positiveTurn, chooseUpperRope(first, second, ai + u, bi + v, dz));
                                orderSign = order.firstAbove;
                                if (dz * orderSign <= clearance * 1.04f) {
                                    first.touchAt(ai + u);
                                    second.touchAt(bi + v);
                                }
                                if (separate(a1, a2, b1, b2, u, v, 0f, 0f, orderSign,
                                        clearance - dz * orderSign, firstFloor, secondFloor)) {
                                    firstBounds.segmentChanged(ai);
                                    secondBounds.segmentChanged(bi);
                                }
                            }
                            // Closest 3D points can lie away from the projected intersection.
                            if (solveCapsule(a1, a2, b1, b2, clearance, orderSign, firstFloor, secondFloor)) {
                                first.touchAt(ai + contact[0]);
                                second.touchAt(bi + contact[1]);
                                firstBounds.segmentChanged(ai);
                                secondBounds.segmentChanged(bi);
                            }
                        }
                    }
                }
            }
        }
    }

    // Match contacts in rope coordinates so two crossings of one pair can keep opposite ordering.
    private CrossingOrder crossingAt(List<CrossingOrder> orders, float a, float b,
                                     boolean positiveTurn, float sign) {
        CrossingOrder nearest = null;
        float best = 3.0625f;
        for (int i = 0; i < orders.size(); i++) {
            CrossingOrder order = orders.get(i);
            if (order.positiveTurn != positiveTurn) continue;
            float da = order.segmentA - a;
            float db = order.segmentB - b;
            float score = da * da + db * db;
            // Two adjacent segments can describe the same crossing at their shared vertex.
            // Other intersections observed in this pass need independent order, even nearby.
            if (order.matchedPass == contactPass && score > 1e-6f) continue;
            if (score < best) {
                best = score;
                nearest = order;
            }
        }
        if (nearest == null) {
            nearest = new CrossingOrder(sign, positiveTurn);
            orders.add(nearest);
        }
        nearest.segmentA = a;
        nearest.segmentB = b;
        nearest.lastSeenFrame = frame;
        nearest.matchedPass = contactPass;
        return nearest;
    }

    // The modeled peg extends from -0.18 to +0.58 radii. Scale its vertical
    // axis to solve a capsule against the rounded cap in a single closest-point query.
    private static void solvePeg(RopePhysics rope, CollisionBounds bounds, String pinId,
                                 Vector3 pin, float radius) {
        if (radius <= 0f || movesWith(rope, pinId)) return;
        float tube = contactClearance(rope.ropeRadius);
        float reach = radius + tube;
        if (!bounds.getWholeRope().overlaps(pin, pin, reach)) return;
        float centerZ = pin.z + radius * 0.20f;
        float scaleZ = reach / (radius * 0.38f + tube);
        float floor = rope.floorZ();
        for (int block = 0; block < bounds.blocks.length; block++) {
            if (!bounds.getBlock(block).overlaps(pin, pin, reach)) continue;
            int end = bounds.endOfBlock(block);
            for (int i = block * SEGMENTS_PER_BLOCK; i < end; i++) {
                Particle a = bounds.particles.get(i), b = bounds.particles.get(i + 1);
                float x = a.pos.x - pin.x, y = a.pos.y - pin.y, z = (a.pos.z - centerZ) * scaleZ;
                float dx = b.pos.x - a.pos.x, dy = b.pos.y - a.pos.y, dz = (b.pos.z - a.pos.z) * scaleZ;
                float lengthSq = dx * dx + dy * dy + dz * dz;
                float t = Math.max(0f, Math.min(1f, -(x * dx + y * dy + z * dz) / Math.max(1e-10f, lengthSq)));
                x += dx * t;
                y += dy * t;
                z += dz * t;
                float gapSq = x * x + y * y + z * z;
                if (gapSq >= reach * reach) continue;
                float wa = a.pinned ? 0f : (1f - t) * a.invMass;
                float wb = b.pinned ? 0f : t * b.invMass;
                float effective = (1f - t) * wa + t * wb;
                if (effective <= 1e-6f) continue;
                // If the descending cap leaves too little room underneath, push
                // sideways to the edge of its footprint at the board surface.
                float target = reach;
                float floorOffset = (floor - centerZ) * scaleZ;
                if (z < 0f && floorOffset > -reach && floorOffset <= 0f) {
                    target = (float) Math.sqrt(reach * reach - floorOffset * floorOffset);
                    z = 0f;
                    gapSq = x * x + y * y;
                    if (gapSq >= target * target) continue;
                    if (gapSq < 1e-10f) {
                        float lateral = (float) Math.sqrt(dx * dx + dy * dy);
                        x = lateral > 1e-5f ? -dy * 1e-5f / lateral : 1e-5f;
                        y = lateral > 1e-5f ? dx * 1e-5f / lateral : 0f;
                        gapSq = 1e-10f;
                    }
                } else if (gapSq < 1e-10f) {
                    z = 1e-5f;
                    gapSq = z * z;
                }
                float gap = (float) Math.sqrt(gapSq);
                float push = Math.min(tube * 0.75f, (target - gap) * 0.85f) / (gap * Math.max(0.5f, effective));
                displaceContact(a, x, y, z / scaleZ, push * wa, floor);
                displaceContact(b, x, y, z / scaleZ, push * wb, floor);
                bounds.segmentChanged(i);
                rope.touchAt(i + t);
            }
        }
    }

    private void solveSelfContacts(RopePhysics rope, CollisionBounds bounds) {
        List<Particle> particles = rope.particles;
        float clearance = contactClearance(2f * rope.ropeRadius);
        float floor = rope.floorZ();
        int gap = rope.selfContactGap();
        for (int a = 0; a + gap < bounds.segmentCount; a++) {
            Particle a1 = particles.get(a), a2 = particles.get(a + 1);
            int first = a + gap;
            for (int block = first / SEGMENTS_PER_BLOCK; block < bounds.blocks.length; block++) {
                if (!bounds.getBlock(block).overlaps(a1.pos, a2.pos, clearance)) continue;
                int last = bounds.endOfBlock(block);
                for (int b = Math.max(first, block * SEGMENTS_PER_BLOCK); b < last; b++) {
                    Particle b1 = particles.get(b), b2 = particles.get(b + 1);
                    if (boundsOverlap(a1.pos, a2.pos, b1.pos, b2.pos, clearance)
                            && solveCapsule(a1, a2, b1, b2, clearance, 0f, floor, floor)) {
                        bounds.segmentChanged(a);
                        bounds.segmentChanged(b);
                    }
                }
            }
        }
    }

    private static float contactClearance(float diameter) {
        // Include the small bounded deviation of the visible spline from its collision segments.
        return diameter * (1f + RopePhysics.SPLINE_CLEARANCE);
    }

    private boolean solveCapsule(Particle a1, Particle a2, Particle b1, Particle b2, float clearance,
                                 float orderSign, float firstFloor, float secondFloor) {
        if (Math.min(a1.pos.z, a2.pos.z) >= Math.max(b1.pos.z, b2.pos.z) + clearance
                || Math.min(b1.pos.z, b2.pos.z) >= Math.max(a1.pos.z, a2.pos.z) + clearance) return false;
        float distanceSquared = Vector3.segmentSegmentDistanceSquared(a1.pos, a2.pos, b1.pos, b2.pos, contact);
        if (distanceSquared >= clearance * clearance) return false;
        float s = contact[0], t = contact[1];
        float distance = (float) Math.sqrt(distanceSquared);
        float dz = interpolate(a1.pos.z, a2.pos.z, s) - interpolate(b1.pos.z, b2.pos.z, t);
        float dx = interpolate(a1.pos.x, a2.pos.x, s) - interpolate(b1.pos.x, b2.pos.x, t);
        float dy = interpolate(a1.pos.y, a2.pos.y, s) - interpolate(b1.pos.y, b2.pos.y, t);
        float oldX = interpolate(a1.contactOrigin.x, a2.contactOrigin.x, s)
                - interpolate(b1.contactOrigin.x, b2.contactOrigin.x, t);
        float oldY = interpolate(a1.contactOrigin.y, a2.contactOrigin.y, s)
                - interpolate(b1.contactOrigin.y, b2.contactOrigin.y, t);
        float oldZ = interpolate(a1.contactOrigin.z, a2.contactOrigin.z, s)
                - interpolate(b1.contactOrigin.z, b2.contactOrigin.z, t);
        if (orderSign * dz < 0f) {
            return separate(a1, a2, b1, b2, s, t, 0f, 0f, orderSign,
                    clearance - orderSign * dz, firstFloor, secondFloor);
        }
        // A fast correction can carry two close, nearly parallel runs past each
        // other between samples. Resolve back to their previous side of contact.
        float oldSq = oldX * oldX + oldY * oldY + oldZ * oldZ;
        float side = dx * oldX + dy * oldY + dz * oldZ;
        if (orderSign == 0f && side <= 0f && oldSq > 0.16f * clearance * clearance) {
            float inv = 1f / (float) Math.sqrt(oldSq);
            return separate(a1, a2, b1, b2, s, t, oldX * inv, oldY * inv, oldZ * inv,
                    clearance - side * inv, firstFloor, secondFloor);
        }
        if (distance < 1e-5f) {
            float sign = orderSign != 0f ? orderSign : oldZ < 0f ? -1f : 1f;
            return separate(a1, a2, b1, b2, s, t, 0f, 0f, sign,
                    clearance - sign * dz, firstFloor, secondFloor);
        }
        float inv = 1f / distance;
        return separate(a1, a2, b1, b2, s, t, dx * inv, dy * inv, dz * inv,
                clearance - distance, firstFloor, secondFloor);
    }

    private static boolean separate(Particle a1, Particle a2, Particle b1, Particle b2, float s, float t,
                                    float nx, float ny, float nz, float correction,
                                    float firstFloor, float secondFloor) {
        if (correction <= 0f) return false;
        boolean vertical = nx == 0f && ny == 0f;
        boolean firstDown = vertical && nz < 0f;
        boolean secondDown = vertical && nz > 0f;
        float wA1 = contactWeight(a1, firstDown, firstFloor) * (1f - s);
        float wA2 = contactWeight(a2, firstDown, firstFloor) * s;
        float wB1 = contactWeight(b1, secondDown, secondFloor) * (1f - t);
        float wB2 = contactWeight(b2, secondDown, secondFloor) * t;
        float effective = (1f - s) * wA1 + s * wA2 + (1f - t) * wB1 + t * wB2;
        if (effective <= 1e-6f) return false;
        float total = wA1 + wA2 + wB1 + wB2;
        float push = correction * 0.86f / Math.max(effective, total * 0.5f);
        if (correction > 1e-5f) {
            slideContact(a1, a2, b1, b2, s, t, nx, ny, nz, correction, firstFloor, secondFloor);
        }
        displaceContact(a1, nx, ny, nz, push * wA1, firstFloor);
        displaceContact(a2, nx, ny, nz, push * wA2, firstFloor);
        displaceContact(b1, nx, ny, nz, -push * wB1, secondFloor);
        displaceContact(b2, nx, ny, nz, -push * wB2, secondFloor);
        return true;
    }

    // Resist only relative movement tangent to the contact. The friction limit
    // scales with the normal correction so a taut cord can slide through a bend.
    private static void slideContact(Particle a1, Particle a2, Particle b1, Particle b2, float s, float t,
                                     float nx, float ny, float nz, float load, float floorA, float floorB) {
        float ax = 1f - s, bx = 1f - t;
        float x = ax * (a1.pos.x - a1.contactOrigin.x) + s * (a2.pos.x - a2.contactOrigin.x)
                - bx * (b1.pos.x - b1.contactOrigin.x) - t * (b2.pos.x - b2.contactOrigin.x);
        float y = ax * (a1.pos.y - a1.contactOrigin.y) + s * (a2.pos.y - a2.contactOrigin.y)
                - bx * (b1.pos.y - b1.contactOrigin.y) - t * (b2.pos.y - b2.contactOrigin.y);
        float z = ax * (a1.pos.z - a1.contactOrigin.z) + s * (a2.pos.z - a2.contactOrigin.z)
                - bx * (b1.pos.z - b1.contactOrigin.z) - t * (b2.pos.z - b2.contactOrigin.z);
        float normal = x * nx + y * ny + z * nz;
        x -= nx * normal;
        y -= ny * normal;
        z -= nz * normal;
        float slipSq = x * x + y * y + z * z;
        if (slipSq < 1e-10f) return;
        float w1 = a1.pinned ? 0f : a1.invMass * ax;
        float w2 = a2.pinned ? 0f : a2.invMass * s;
        float w3 = b1.pinned ? 0f : b1.invMass * bx;
        float w4 = b2.pinned ? 0f : b2.invMass * t;
        float mass = ax * w1 + s * w2 + bx * w3 + t * w4;
        float drag = Math.min(0.32f, 0.48f * load / (float) Math.sqrt(slipSq)) / Math.max(0.5f, mass);
        displaceContact(a1, x, y, z, -drag * w1, floorA);
        displaceContact(a2, x, y, z, -drag * w2, floorA);
        displaceContact(b1, x, y, z, drag * w3, floorB);
        displaceContact(b2, x, y, z, drag * w4, floorB);
    }

    private static float contactWeight(Particle particle, boolean downward, float floor) {
        return particle.pinned || (downward && particle.pos.z <= floor + 1e-5f) ? 0f : particle.invMass;
    }

    private static void displaceContact(Particle particle, float x, float y, float z, float amount, float floor) {
        if (amount == 0f) return;
        float dx = x * amount;
        float dy = y * amount;
        float dz = Math.max(floor - particle.pos.z, z * amount);
        particle.pos.add(dx, dy, dz);
        // Contact projection corrects geometry without acting like a spring impulse.
        particle.prevPos.add(dx, dy, dz);
    }

    public void resolveAnchorMotion() {
        resolveAnchorMotion(null);
    }

    public void resolveAnchorMotion(String movingAnchorId) {
        for (int i = 0; i < ropes.size(); i++) {
            RopePhysics rope = ropes.get(i);
            if (movesWith(rope, movingAnchorId)) rope.updateConstraints();
        }
        solveBoardCollisions();
        solveRopeCollisions(movingAnchorId);
        solveBoardCollisions();
        finishMotion();
    }

    private static boolean movesWith(RopePhysics rope, String anchorId) {
        return anchorId == null || anchorId.equals(rope.startAnchorId) || anchorId.equals(rope.endAnchorId);
    }

    private float chooseUpperRope(RopePhysics first, RopePhysics second, float a, float b, float dz) {
        // Lifting a tip does not lift the entire strand through a cord above it.
        if (Math.abs(dz) > 0.015f * (first.ropeRadius + second.ropeRadius)) return Math.signum(dz);
        if (isLiftedTip(first, a)) return 1f;
        if (isLiftedTip(second, b)) return -1f;
        return dz >= 0f ? 1f : -1f;
    }

    private boolean isLiftedTip(RopePhysics rope, float index) {
        return (index <= 2f && rope.startAnchorId.equals(liftedAnchorId))
                || (index >= rope.particles.size() - 3 && rope.endAnchorId.equals(liftedAnchorId));
    }

    private void finishMotion() {
        for (int i = 0; i < ropes.size(); i++) {
            RopePhysics rope = ropes.get(i);
            float limit = rope.ropeRadius * 0.36f;
            for (int j = 0; j < rope.particles.size(); j++) {
                Particle particle = rope.particles.get(j);
                particle.contactOrigin.set(particle.pos);
                float speedSq = particle.pos.distanceSquared(particle.prevPos);
                if (speedSq > limit * limit) {
                    particle.prevPos.sub(particle.pos).scale(limit / (float) Math.sqrt(speedSq)).add(particle.pos);
                }
            }
        }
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
        for (int i = 0; i < ropes.size(); i++) {
            RopePhysics rope = ropes.get(i);
            float minZ = rope.floorZ();
            List<Particle> particles = rope.particles;
            for (int j = 0; j < particles.size(); j++) {
                Particle p = particles.get(j);
                if (!p.pinned && p.pos.z < minZ) {
                    p.pos.z = minZ;
                    p.prevPos.z = minZ;
                    // Friction on board plane
                    p.prevPos.x = p.pos.x - (p.pos.x - p.prevPos.x) * 0.85f;
                    p.prevPos.y = p.pos.y - (p.pos.y - p.prevPos.y) * 0.85f;
                }
            }
        }
    }
}