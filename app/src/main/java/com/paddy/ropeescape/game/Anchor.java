package com.paddy.ropeescape.game;

import com.paddy.ropeescape.physics.Vector3;

public class Anchor {
    public String id;
    public boolean fixed;
    public BoardSlot currentSlot;
    public final Vector3 worldPos = new Vector3();
    public int colorHex;
    public float radius = 0.22f;
    public boolean lifted = false;

    private final float[] rgba = new float[4];

    public Anchor(String id, boolean fixed, int colorHex) {
        this.id = id;
        this.fixed = fixed;
        this.colorHex = colorHex;

        Anchor.unpackColor(colorHex, rgba);
    }

    static void unpackColor(int color, float[] rgba) {
        rgba[0] = ((color >>> 16) & 255) / 255f;
        rgba[1] = ((color >>> 8) & 255) / 255f;
        rgba[2] = (color & 255) / 255f;
        int alpha = color >>> 24;
        rgba[3] = alpha == 0 ? 1f : alpha / 255f;
    }

    public void setSlot(BoardSlot slot) {
        if (currentSlot != null) {
            currentSlot.isOccupied = false;
            currentSlot.currentAnchor = null;
        }
        currentSlot = slot;
        if (slot != null) {
            slot.isOccupied = true;
            slot.currentAnchor = this;
            worldPos.set(slot.worldPos);
        }
    }

    /** Visible peg radius. The original, larger hit area is kept for touch input. */
    public float pegRadius() {
        return radius * 0.84f;
    }

    public boolean isFixed() {
        return fixed;
    }

    public boolean isLifted() {
        return lifted;
    }

    public float[] getColorRGBA() {
        return rgba;
    }
}