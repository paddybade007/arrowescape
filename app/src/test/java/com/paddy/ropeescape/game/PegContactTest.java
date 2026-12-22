package com.paddy.ropeescape.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.paddy.ropeescape.physics.RopePhysics;
import com.paddy.ropeescape.physics.Vector3;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class PegContactTest {
    private static final float RIM = new Anchor("peg", false, 0).pegRadius();

    @Test
    public void cordWithHalfItsWidthOutsideTheCircleIsClear() {
        assertTrue(tangledAt(RIM).isEmpty());
        assertTrue(tangledAt(RIM + 0.02f).isEmpty());
    }

    @Test
    public void cordWithItsCenterlineInsideTheCircleStaysTangled() {
        assertEquals(2, tangledAt(RIM - 0.02f).size());
    }

    @Test
    public void centerlineCrossingsStillBlockRelease() {
        Rope horizontal = rope("horizontal", -1f, 0f, 1f, 0f);
        Rope vertical = rope("vertical", 0f, -1f, 0f, 1f);
        assertEquals(2, new UntangleDetector().findTangledRopes(Arrays.asList(horizontal, vertical)).size());
    }

    private List<Rope> tangledAt(float distance) {
        Rope edge = rope("edge", -1f, distance, 1f, distance);
        Rope circle = rope("circle", 0f, 0f, 0f, -1f);
        return new UntangleDetector().findTangledRopes(Arrays.asList(edge, circle));
    }

    private Rope rope(String id, float x0, float y0, float x1, float y1) {
        Anchor start = new Anchor(id + "-start", false, 0);
        Anchor end = new Anchor(id + "-end", false, 0);
        start.worldPos.set(x0, y0, 0f);
        end.worldPos.set(x1, y1, 0f);
        RopePhysics physics = new RopePhysics(id, start.id, end.id, 0, start.worldPos, end.worldPos, 6, 0f);
        for (int i = 0; i < physics.splinePoints.length; i++) {
            float t = (float) i / (physics.splinePoints.length - 1);
            Vector3 point = physics.splinePoints[i];
            point.set(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, 0.07f);
        }
        return new Rope(id, start, end, physics, 0);
    }
}
